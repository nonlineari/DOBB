import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * C64 CRT demoscene plugged into GravityDesktop.
 * Hears {@code <media>.gravity/mix.wav}. The raster target is FL minus FR
 * from the same gravity split, so the picture follows Gravity audio.
 *
 * The logical part is 320×200. Tab (or a mode id on the command line) scans
 * it out through a Video Seven VEGA, VBE 1.2, or UniVBE framebuffer at the
 * matching multi-sync timing. See {@link DisplayMode}.
 *
 * Build: javac GravityDesktop.java DemosceneEngine.java
 */
public final class DemosceneEngine {

    static final int W = 320;
    static final int H = 200;
    static final int PART = 30;

    private static DemosceneEngine openEngine;

    private final JFrame frame;
    private final Screen screen;
    private final JLabel help;
    private final GravityTake take;
    private final Part part;
    private final int[] cells = new int[W * H];
    private DisplayMode mode;
    private Framebuffer fb;
    private javax.swing.Timer timer;
    private final String ffmpeg;
    private final String ffplay;

    private volatile boolean running = true;
    private volatile float fl;
    private volatile float fr;
    private Process playProc;
    private Process flProc;
    private Process frProc;
    private Thread flThread;
    private Thread frThread;

    private double partTime;
    private float playerY = 100;
    private float unsync;
    private int lives = 3;
    private int score;
    private boolean punched;
    private boolean punchRequest;
    private boolean spaceDown;
    private boolean finished;
    private boolean won;
    private boolean upHeld;
    private boolean downHeld;
    private long lastNanos;
    private float flShow;
    private float frShow;

    private DemosceneEngine(Window owner, GravityTake take, DisplayMode initial, Part part) {
        this.take = take;
        this.part = part == null ? Part.JEANS : part;
        this.ffmpeg = bin("FFMPEG_PATH", "/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg");
        this.ffplay = bin("FFPLAY_PATH", "/usr/bin/ffplay", "/usr/local/bin/ffplay");
        frame = new JFrame("JEANSCENE 64");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        screen = new Screen();
        screen.setPreferredSize(new Dimension(960, 600));
        screen.setBackground(Color.BLACK);
        screen.setFocusable(true);
        help = new JLabel(" ");
        help.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        help.setForeground(new Color(0x9b, 0xe7, 0xff));
        help.setOpaque(true);
        help.setBackground(new Color(0x09, 0x09, 0x0f));
        frame.add(screen, BorderLayout.CENTER);
        frame.add(help, BorderLayout.SOUTH);
        setMode(initial == null ? DisplayMode.SCAN : initial);
        frame.pack();
        if (owner != null) frame.setLocationRelativeTo(owner);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) { shutdown(); }
        });
        bindKeys();
        frame.setVisible(true);
        screen.requestFocusInWindow();
        lastNanos = System.nanoTime();
        timer = new javax.swing.Timer(mode.frameMillis(), e -> tick());
        timer.start();
        startAudio();
    }

    /** Opens the part on the Scantronics 320×200 line-doubled timing. */
    public static String open(Window owner, String mediaPath) {
        return open(owner, mediaPath, DisplayMode.SCAN);
    }

    /**
     * Opens the part on a VEGA, VBE, or UniVBE mode.
     * Returns a status line, or an error starting with "DEMO:".
     */
    public static String open(Window owner, String mediaPath, DisplayMode mode) {
        return open(owner, mediaPath, mode, Part.JEANS);
    }

    /** Opens one part on a VEGA, VBE, or UniVBE mode. */
    public static String open(Window owner, String mediaPath, DisplayMode mode, Part part) {
        if (mediaPath == null || !new File(mediaPath).isFile()) {
            return "DEMO: download or select a file first";
        }
        GravityTake take;
        try {
            take = resolve(new File(mediaPath));
        } catch (IOException ex) {
            return "DEMO: " + ex.getMessage();
        }
        if (take == null || !take.ok || take.mix == null || !take.mix.isFile()) {
            return "DEMO: no gravity mix — leave gravity on, then download or SAVE again";
        }
        if (openEngine != null) openEngine.shutdown();
        DisplayMode chosen = mode == null ? DisplayMode.SCAN : mode;
        Part chosenPart = part == null ? Part.JEANS : part;
        openEngine = new DemosceneEngine(owner, take, chosen, chosenPart);
        return "DEMO " + chosenPart.label + " — " + take.mediaName + " — " + take.layout
            + " mix — " + chosen.shortName();
    }

    private void setMode(DisplayMode next) {
        if (next == null || !next.fits()) return;
        mode = next;
        fb = new Framebuffer(next);
        frame.setTitle(part.label + "  —  " + take.mediaName + "  —  " + next.shortName());
        if (help != null) help.setText(next.helpLine(0));
        if (timer != null) timer.setDelay(next.frameMillis());
    }

    static GravityTake resolve(File media) throws IOException {
        File json = new File(media.getAbsolutePath() + ".gravity.json");
        if (!json.isFile()) return null;
        String text = Files.readString(json.toPath(), StandardCharsets.UTF_8);
        GravityTake take = new GravityTake();
        take.mediaName = media.getName();
        take.ok = truth(text, "ok");
        take.layout = str(text, "layout");
        take.mix = fileOrNull(str(text, "mix"));
        take.split = splitFiles(text);
        if (take.layout == null) take.layout = "stereo";
        return take;
    }

    /** Raster row the player chases. FL−FR is the gravity stereo picture. */
    static int targetY(float fl, float fr, double t) {
        double amp = t < 6 ? 0.35 : t < 16 ? 0.72 : 1.0;
        double y = 100 + (fl - fr) * 76 * amp + Math.sin(t * 1.25) * 14 * amp;
        y += (fl + fr - 1.0) * 8 * amp;
        if (y < 22) return 22;
        if (y > 178) return 178;
        return (int) y;
    }

    static int windowHalf(double t) {
        if (t < 8) return 26;
        if (t < 18) return 16;
        return 11;
    }

    private void startAudio() {
        try {
            ProcessBuilder play = new ProcessBuilder(ffplay, "-nodisp", "-autoexit", "-loglevel", "error",
                take.mix.getAbsolutePath());
            play.redirectError(ProcessBuilder.Redirect.DISCARD);
            play.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            playProc = play.start();
        } catch (IOException ex) {
            score = 0;
        }
        File flWav = channel("FL");
        File frWav = channel("FR");
        if (flWav == null) flWav = take.mix;
        if (frWav == null) frWav = take.mix;
        flProc = spawnMeter(flWav);
        frProc = spawnMeter(frWav);
        flThread = meterThread(flProc, true);
        frThread = meterThread(frProc, false);
        if (flThread != null) flThread.start();
        if (frThread != null) frThread.start();
    }

    private File channel(String label) {
        if (take.split == null) return null;
        String suffix = "/" + label + ".wav";
        for (File f : take.split) {
            if (f.getPath().endsWith(suffix) && f.isFile()) return f;
        }
        return null;
    }

    private Process spawnMeter(File wav) {
        try {
            ProcessBuilder pb = new ProcessBuilder(ffmpeg, "-v", "error", "-i", wav.getAbsolutePath(),
                "-f", "s16le", "-ac", "1", "-ar", "48000", "-");
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            return pb.start();
        } catch (IOException ex) {
            return null;
        }
    }

    private Thread meterThread(Process proc, boolean left) {
        if (proc == null) return null;
        Thread t = new Thread(() -> {
            byte[] buf = new byte[960 * 2];
            float peak = 0.02f;
            try (InputStream in = proc.getInputStream()) {
                while (running) {
                    if (!readFully(in, buf)) break;
                    double acc = 0;
                    for (int i = 0; i < buf.length; i += 2) {
                        int s = (buf[i] & 0xff) | (buf[i + 1] << 8);
                        acc += (double) s * s;
                    }
                    float rms = (float) Math.sqrt(acc / 960) / 32768f;
                    peak = Math.max(rms, peak * 0.997f);
                    float level = Math.min(1f, rms / peak);
                    if (left) fl = level;
                    else fr = level;
                }
            } catch (IOException ignored) {
            }
        }, left ? "gravity-fl" : "gravity-fr");
        t.setDaemon(true);
        return t;
    }

    private void tick() {
        if (!running) return;
        long now = System.nanoTime();
        float dt = (now - lastNanos) / 1_000_000_000f;
        lastNanos = now;
        if (dt > 0.05f) dt = 0.05f;
        flShow = flShow * 0.82f + fl * 0.18f;
        frShow = frShow * 0.82f + fr * 0.18f;
        if (!finished) {
            partTime += dt;
            float dir = (downHeld ? 1 : 0) - (upHeld ? 1 : 0);
            playerY += dir * 170f * dt;
            if (playerY < 20) playerY = 20;
            if (playerY > 180) playerY = 180;
            int target = targetY(flShow, frShow, partTime);
            int half = windowHalf(partTime);
            boolean locked = Math.abs(playerY - target) <= half;
            if (partTime >= 5) {
                if (locked) {
                    unsync = 0;
                    score += (int) (dt * 120);
                } else {
                    unsync += dt;
                    if (unsync > 1.2f) {
                        lives--;
                        unsync = 0;
                        if (lives <= 0) {
                            finished = true;
                            won = false;
                        }
                    }
                }
            } else if (locked) {
                score += (int) (dt * 80);
            }
            if (punchRequest) {
                if (!punched && partTime >= 22.6 && partTime <= 23.6) {
                    punched = true;
                    score += 500;
                }
                punchRequest = false;
            }
            if (partTime >= PART && !finished) {
                finished = true;
                won = lives > 0;
            }
        }
        screen.repaint();
    }

    private void bindKeys() {
        screen.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_UP || e.getKeyCode() == KeyEvent.VK_W) upHeld = true;
                if (e.getKeyCode() == KeyEvent.VK_DOWN || e.getKeyCode() == KeyEvent.VK_S) downHeld = true;
                if (e.getKeyCode() == KeyEvent.VK_SPACE && !spaceDown) {
                    spaceDown = true;
                    punchRequest = true;
                }
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) frame.dispose();
            }
            @Override public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_UP || e.getKeyCode() == KeyEvent.VK_W) upHeld = false;
                if (e.getKeyCode() == KeyEvent.VK_DOWN || e.getKeyCode() == KeyEvent.VK_S) downHeld = false;
                if (e.getKeyCode() == KeyEvent.VK_SPACE) spaceDown = false;
            }
        });
    }

    private void shutdown() {
        running = false;
        if (timer != null) timer.stop();
        destroy(playProc);
        destroy(flProc);
        destroy(frProc);
        if (openEngine == this) openEngine = null;
    }

    private static void destroy(Process p) {
        if (p != null && p.isAlive()) p.destroy();
    }

    private final class Screen extends JPanel {
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            double t = partTime;
            int border = borderColor(t);
            fill(g2, 0, 0, 1, 1, 0, 0, W, H, border);
            fill(g2, 0, 0, 1, 1, 16, 12, W - 32, H - 24, 6);
            if (part == Part.PLASMA) drawPlasma(g2, t);
            else if (part == Part.MOONSHINE) drawMoonshine(g2, t);
            else drawJeans(g2, t);
            drawMeters(g2, 0, 0, 1, 1);
            drawRaster(g2, 0, 0, 1, 1, t);
            fb.present(cells, border, part == Part.PLASMA);
            if (help != null) help.setText(mode.helpLine(fb.switches));
            int dw = fb.image.getWidth();
            int dh = fb.image.getHeight();
            double scale = Math.min(getWidth() / (double) dw, getHeight() / (double) dh);
            int pw = Math.max(1, (int) (dw * scale));
            int ph = Math.max(1, (int) (dh * scale));
            int ox = (getWidth() - pw) / 2;
            int oy = (getHeight() - ph) / 2;
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.drawImage(fb.image, ox, oy, pw, ph, null);
        }
    }

    private int borderColor(double t) {
        if (finished && !won) return 2;
        if (partTime >= 5 && unsync > 0.55) return 2;
        if (flShow + frShow > 1.2f) return 14;
        if ((int) (t * 2) % 2 == 0) return 14;
        return 6;
    }

    private void drawJeans(Graphics2D g, double t) {
        if (t < 4.6) drawBoot(g, 0, 0, 1, 1, t);
        else if (t < 11) drawLogo(g, 0, 0, 1, 1, t);
        else if (t < 19) drawRoom(g, 0, 0, 1, 1, t);
        else if (t < 24) drawPun(g, 0, 0, 1, 1, t);
        else drawEnd(g, 0, 0, 1, 1, t);
        if (t >= 4.6 && t < 27) {
            drawScroll(g, 0, 0, 1, 1, t,
                "   SWEENEY HAS GREAT JEANS   ***   YOU SEE WHAT I DID THERE   ***   FL FR MIX   ***   ");
        }
    }

    /**
     * Moonshine Racers as it appears in the clip: sepia title and hotrod,
     * sunset overland, then the desert race behind the car with the clock,
     * the map, and the sheriff blockade.
     */
    /** XOR plasma: pixel (x + frame) ^ (y + frame), the 486 mode 101h loop. */
    private void drawPlasma(Graphics2D g, double t) {
        int frame = (int) (t * 60);
        for (int y = 0; y < H; y++) {
            int row = y * W;
            int yf = y * 2 + frame;
            for (int x = 0; x < W; x++) cells[row + x] = ((x * 2) + frame) ^ yf;
        }
    }

    private void drawMoonshine(Graphics2D g, double t) {
        if (t < 6) drawTitleCard(g, t);
        else if (t < 12) drawOverland(g, t);
        else if (t < 18) drawHighway(g, t);
        else drawDesertRace(g, t);
    }

    private void drawTitleCard(Graphics2D g, double t) {
        fill(g, 0, 0, 1, 1, 16, 12, W - 32, H - 24, 9);
        for (int y = 40; y < 150; y += 3) fill(g, 0, 0, 1, 1, 20, y, 280, 1, 8);
        text(g, 0, 0, 1, 1, "MOONSHINE", 70, 18, 2, 1);
        text(g, 0, 0, 1, 1, "RACERS", 118, 38, 1, 7);
        fill(g, 0, 0, 1, 1, 48, 78, 4, 28, 9);
        fill(g, 0, 0, 1, 1, 36, 70, 28, 4, 9);
        fill(g, 0, 0, 1, 1, 24, 64, 22, 3, 9);
        int tumble = (int) (t * 18) % 40;
        barrel(g, 28, 96 + tumble / 4);
        barrel(g, 52, 118);
        barrel(g, 70, 108 - tumble / 5);
        int bob = (int) (Math.sin(t * 3) * 2);
        fill(g, 0, 0, 1, 1, 96, 96 + bob, 150, 22, 8);
        fill(g, 0, 0, 1, 1, 168, 86 + bob, 46, 16, 15);
        fill(g, 0, 0, 1, 1, 214, 92 + bob, 36, 18, 7);
        fill(g, 0, 0, 1, 1, 108, 112 + bob, 16, 12, 0);
        fill(g, 0, 0, 1, 1, 200, 112 + bob, 16, 12, 0);
        text(g, 0, 0, 1, 1, "HOTROD", 128, 102 + bob, 1, 1);
        text(g, 0, 0, 1, 1, "MILLENNIUM", 20, 168, 1, 14);
    }

    private void barrel(Graphics2D g, int x, int y) {
        fill(g, 0, 0, 1, 1, x, y, 16, 12, 8);
        fill(g, 0, 0, 1, 1, x, y + 4, 16, 2, 9);
    }

    private void drawOverland(Graphics2D g, double t) {
        fill(g, 0, 0, 1, 1, 16, 12, W - 32, 70, 7);
        fill(g, 0, 0, 1, 1, 140, 36, 40, 10, 1);
        fill(g, 0, 0, 1, 1, 132, 42, 56, 12, 1);
        fill(g, 0, 0, 1, 1, 140, 52, 40, 8, 1);
        fill(g, 0, 0, 1, 1, 16, 78, W - 32, 22, 9);
        fill(g, 0, 0, 1, 1, 16, 92, W - 32, 18, 2);
        fill(g, 0, 0, 1, 1, 16, 108, W - 32, 64, 5);
        int sway = (int) (Math.sin(t) * 10);
        for (int i = 0; i < 8; i++) {
            int y = 112 + i * 6;
            int x = 150 + sway + (i % 2 == 0 ? -i : i * 2);
            fill(g, 0, 0, 1, 1, x, y, 8, 2, 12);
        }
        fill(g, 0, 0, 1, 1, 36, 156, 18, 8, 8);
        fill(g, 0, 0, 1, 1, 40, 152, 10, 6, 7);
    }

    private void drawHighway(Graphics2D g, double t) {
        fill(g, 0, 0, 1, 1, 16, 12, W - 32, 78, 8);
        fill(g, 0, 0, 1, 1, 200, 28, 36, 8, 7);
        fill(g, 0, 0, 1, 1, 192, 34, 52, 10, 7);
        fill(g, 0, 0, 1, 1, 16, 86, W - 32, 28, 5);
        for (int i = 0; i < 8; i++) pine(g, 24 + i * 16, 70);
        for (int i = 0; i < 6; i++) pine(g, 200 + i * 16, 74);
        int sway = (int) ((flShow - frShow) * 20);
        for (int y = 112; y < 172; y++) {
            float k = (y - 112) / 60f;
            int half = (int) (10 + k * 70);
            int cx = 200 + (int) ((1f - k) * sway);
            fill(g, 0, 0, 1, 1, cx - half, y, half * 2, 1, 0);
            if ((y / 6) % 2 == 0) fill(g, 0, 0, 1, 1, cx - half, y, 2, 1, 1);
        }
        int bob = (int) (Math.sin(t * 4) * 1);
        fill(g, 0, 0, 1, 1, 28, 124 + bob, 70, 16, 1);
        fill(g, 0, 0, 1, 1, 28, 138 + bob, 70, 14, 0);
        fill(g, 0, 0, 1, 1, 36, 142 + bob, 8, 8, 1);
        fill(g, 0, 0, 1, 1, 48, 118 + bob, 16, 6, 14);
        text(g, 0, 0, 1, 1, "*", 40, 128 + bob, 1, 0);
    }

    private void pine(Graphics2D g, int x, int y) {
        fill(g, 0, 0, 1, 1, x + 4, y, 4, 22, 9);
        fill(g, 0, 0, 1, 1, x, y - 16, 12, 10, 5);
        fill(g, 0, 0, 1, 1, x + 2, y - 26, 8, 12, 5);
    }

    private void drawDesertRace(Graphics2D g, double t) {
        fill(g, 0, 0, 1, 1, 16, 12, W - 32, 36, 15);
        text(g, 0, 0, 1, 1, "TEMP", 20, 16, 1, 2);
        fill(g, 0, 0, 1, 1, 20, 26, 4, 18, 8);
        fill(g, 0, 0, 1, 1, 36, 18, 36, 22, 1);
        fill(g, 0, 0, 1, 1, 40, 22, 28, 14, 0);
        text(g, 0, 0, 1, 1, clockLine(t), 84, 18, 1, 0);
        text(g, 0, 0, 1, 1, String.valueOf(3 + (int) (t % 8)), 150, 30, 1, 2);
        portrait(g, 250, 16, t >= 24);
        fill(g, 0, 0, 1, 1, 16, 48, W - 32, 28, 8);
        fill(g, 0, 0, 1, 1, 40, 58, 36, 14, 9);
        fill(g, 0, 0, 1, 1, 200, 52, 48, 18, 9);
        fill(g, 0, 0, 1, 1, 24, 62, 22, 12, 1);
        text(g, 0, 0, 1, 1, "VOTE", 26, 64, 1, 2);
        int sway = (int) ((flShow - frShow) * 30);
        for (int y = 78; y < 168; y++) {
            float k = (y - 78) / 90f;
            int half = (int) (8 + k * 90);
            int cx = 160 + (int) ((1f - k) * sway);
            fill(g, 0, 0, 1, 1, cx - half, y, half * 2, 1, 12);
            fill(g, 0, 0, 1, 1, cx - half, y, 2, 1, 1);
            fill(g, 0, 0, 1, 1, cx + half - 2, y, 2, 1, 1);
            if ((y / 7) % 2 == 0) fill(g, 0, 0, 1, 1, cx - 1, y, 3, 1, 7);
        }
        if (t >= 24) {
            sheriffCar(g, 108, 118);
            sheriffCar(g, 148, 122);
            sheriffCar(g, 188, 118);
            text(g, 0, 0, 1, 1, "OUT OF TIME", 88, 100, 1, 1);
        }
        int car = 148 + sway / 5;
        fill(g, 0, 0, 1, 1, car, 150, 28, 12, 7);
        fill(g, 0, 0, 1, 1, car + 6, 146, 16, 6, 9);
        fill(g, 0, 0, 1, 1, car + 2, 158, 6, 5, 0);
        fill(g, 0, 0, 1, 1, car + 20, 158, 6, 5, 0);
        fill(g, 0, 0, 1, 1, 250, 150, 40, 18, 15);
        fill(g, 0, 0, 1, 1, 254, 156, 28, 3, 2);
        fill(g, 0, 0, 1, 1, 268, 154, 2, 8, 0);
        if (t >= 22.2 && t <= 23.8 && ((int) (t * 8) % 2 == 0)) {
            text(g, 0, 0, 1, 1, "SPACE", 118, 132, 2, 1);
        }
        if (finished && !won) text(g, 0, 0, 1, 1, "OFF THE ROAD", 70, 108, 1, 10);
        else if (finished) text(g, 0, 0, 1, 1, "SCORE " + score, 100, 108, 1, 1);
    }

    private String clockLine(double t) {
        if (t >= 24) return "OUT OF TIME";
        if (t >= 21) return "WATCH THE ROAD";
        return "MAYBE";
    }

    private void portrait(Graphics2D g, int x, int y, boolean sheriff) {
        fill(g, 0, 0, 1, 1, x, y, 28, 26, 1);
        fill(g, 0, 0, 1, 1, x + 6, y + 8, 16, 14, 8);
        fill(g, 0, 0, 1, 1, x + 8, y + 12, 3, 3, 0);
        fill(g, 0, 0, 1, 1, x + 16, y + 12, 3, 3, 0);
        if (sheriff) fill(g, 0, 0, 1, 1, x + 4, y + 2, 20, 6, 9);
        else fill(g, 0, 0, 1, 1, x + 8, y + 4, 12, 6, 7);
    }

    private void sheriffCar(Graphics2D g, int x, int y) {
        fill(g, 0, 0, 1, 1, x, y, 28, 8, 1);
        fill(g, 0, 0, 1, 1, x, y + 6, 28, 6, 0);
        fill(g, 0, 0, 1, 1, x + 8, y - 4, 10, 4, 14);
        text(g, 0, 0, 1, 1, "*", x + 2, y, 1, 0);
    }

    private void drawBoot(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        text(g, ox, oy, sx, sy, "**** COMMODORE 64 BASIC V2 ****", 28, 28, 1, 1);
        text(g, ox, oy, sx, sy, "64K RAM SYSTEM  38911 BYTES FREE", 24, 48, 1, 15);
        String[] lines = {
            "READY.",
            "LOAD \"JEANS\",8,1",
            "SEARCHING FOR JEANS",
            "LOADING",
            "READY.",
            "RUN"
        };
        int n = Math.min(lines.length, (int) (t / 0.65));
        for (int i = 0; i < n; i++) text(g, ox, oy, sx, sy, lines[i], 16, 72 + i * 12, 1, 1);
    }

    private void drawLogo(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        copper(g, ox, oy, sx, sy, t);
        text(g, ox, oy, sx, sy, "GREAT", 78, 48, 3, 7);
        text(g, ox, oy, sx, sy, "JEANS", 70, 82, 3, 14);
        text(g, ox, oy, sx, sy, "GRAVITY AUDIO", 86, 118, 1, 3);
    }

    private void drawRoom(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        fill(g, ox, oy, sx, sy, 16, 120, W - 32, 56, 11);
        fill(g, ox, oy, sx, sy, 16, 12, W - 32, 108, 15);
        int pose = t < 13.5 ? 0 : t < 16.5 ? 1 : 2;
        if (pose == 0) {
            chair(g, 108, 78);
            drawWoman(g, 124, 52, 0);
        } else if (pose == 1) {
            chair(g, 48, 86);
            drawWoman(g, 150, 40, 1);
        } else {
            chair(g, 118, 96);
            drawWoman(g, 132, 36, 2);
        }
        text(g, ox, oy, sx, sy, "SWEENEY HAS GREAT JEANS", 36, 22, 1, 1);
    }

    private void chair(Graphics2D g, int x, int y) {
        fill(g, 0, 0, 1, 1, x, y, 70, 28, 6);
        fill(g, 0, 0, 1, 1, x - 6, y + 22, 82, 16, 6);
        fill(g, 0, 0, 1, 1, x + 8, y - 8, 12, 18, 14);
        fill(g, 0, 0, 1, 1, x + 46, y - 8, 12, 18, 14);
    }

    /** Woman from the jeans clip: long hair, denim jacket, jeans. 0 sit, 1 hands on hips, 2 shrug. */
    private void drawWoman(Graphics2D g, int x, int y, int pose) {
        int hair = 7;
        fill(g, 0, 0, 1, 1, x + 2, y, 28, pose == 0 ? 36 : 52, hair);
        fill(g, 0, 0, 1, 1, x - 2, y + 10, 8, pose == 0 ? 28 : 40, hair);
        fill(g, 0, 0, 1, 1, x + 26, y + 10, 8, pose == 0 ? 28 : 40, hair);
        fill(g, 0, 0, 1, 1, x + 8, y + 6, 16, 14, 1);
        fill(g, 0, 0, 1, 1, x + 6, y + 20, 20, 18, 14);
        fill(g, 0, 0, 1, 1, x + 10, y + 24, 12, 8, 6);
        if (pose == 0) {
            fill(g, 0, 0, 1, 1, x - 8, y + 28, 14, 6, 14);
            fill(g, 0, 0, 1, 1, x + 26, y + 28, 14, 6, 14);
            fill(g, 0, 0, 1, 1, x + 4, y + 38, 24, 14, 6);
        } else if (pose == 1) {
            fill(g, 0, 0, 1, 1, x - 6, y + 28, 12, 6, 14);
            fill(g, 0, 0, 1, 1, x + 26, y + 28, 12, 6, 14);
            fill(g, 0, 0, 1, 1, x + 8, y + 38, 8, 28, 6);
            fill(g, 0, 0, 1, 1, x + 18, y + 38, 8, 28, 6);
        } else {
            fill(g, 0, 0, 1, 1, x - 16, y + 24, 22, 6, 14);
            fill(g, 0, 0, 1, 1, x + 26, y + 24, 22, 6, 14);
            fill(g, 0, 0, 1, 1, x + 6, y + 38, 8, 30, 6);
            fill(g, 0, 0, 1, 1, x + 18, y + 38, 8, 30, 6);
        }
    }

    private void drawPun(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        copper(g, ox, oy, sx, sy, t);
        boolean jeans = t >= 21.2;
        text(g, ox, oy, sx, sy, jeans ? "JEANS" : "GENES", 70, 58, 3, jeans ? 14 : 1);
        text(g, ox, oy, sx, sy, jeans ? "ONE LETTER. ONE POCKET." : "IN THE CODE", 52, 100, 1, 7);
        if (t >= 22.2 && t <= 23.8 && ((int) (t * 8) % 2 == 0)) {
            text(g, ox, oy, sx, sy, "SPACE", 124, 124, 2, 7);
        }
    }

    private void drawEnd(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        copper(g, ox, oy, sx, sy, t);
        if (finished && !won) {
            text(g, ox, oy, sx, sy, "?RASTER ERROR", 58, 64, 2, 10);
            text(g, ox, oy, sx, sy, "READY.", 16, 100, 1, 1);
            return;
        }
        text(g, ox, oy, sx, sy, "YOU SEE WHAT", 46, 48, 2, 1);
        text(g, ox, oy, sx, sy, "I DID THERE", 58, 72, 2, 7);
        if (punched) text(g, ox, oy, sx, sy, "PUNCHED", 112, 108, 1, 13);
        text(g, ox, oy, sx, sy, "SCORE " + score, 88, 128, 1, 3);
    }

    private void drawScroll(Graphics2D g, int ox, int oy, int sx, int sy, double t, String msg) {
        int shift = (int) (t * 28) % (msg.length() * 6);
        fill(g, ox, oy, sx, sy, 16, H - 28, W - 32, 12, 0);
        text(g, ox, oy, sx, sy, msg + msg, 16 - shift, H - 26, 1, 7);
    }

    private void drawMeters(Graphics2D g, int ox, int oy, int sx, int sy) {
        int h = (int) (flShow * 80);
        fill(g, ox, oy, sx, sy, W - 14, 100 - h, 4, h, 14);
        h = (int) (frShow * 80);
        fill(g, ox, oy, sx, sy, W - 8, 100 - h, 4, h, 3);
        text(g, ox, oy, sx, sy, livesText(), 18, 14, 1, 1);
        text(g, ox, oy, sx, sy, clock(), W - 78, 14, 1, 1);
    }

    private void drawRaster(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        int target = targetY(flShow, frShow, t);
        int y = Math.round(playerY);
        int mark = part == Part.PLASMA ? 256 : 7;
        int bar = part == Part.PLASMA
            ? 257
            : (partTime >= 5 && Math.abs(playerY - target) <= windowHalf(t)) ? 1 : 10;
        fill(g, ox, oy, sx, sy, 16, target - 1, 8, 3, mark);
        fill(g, ox, oy, sx, sy, 16, y - 1, W - 32, 3, bar);
    }

    private String livesText() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 3; i++) b.append(i < lives ? "*" : ".");
        return b.toString();
    }

    private String clock() {
        int s = Math.min(PART, (int) partTime);
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    private void copper(Graphics2D g, int ox, int oy, int sx, int sy, double t) {
        int[] cols = {14, 3, 6, 4, 7, 13, 1, 7};
        for (int i = 0; i < cols.length; i++) {
            int y = 20 + i * 16 + (int) (Math.sin(t * 2 + i) * (6 + flShow * 10));
            fill(g, ox, oy, sx, sy, 16, y, W - 32, 6, cols[i]);
        }
    }

    private void fill(Graphics2D g, int ox, int oy, int sx, int sy,
                      int x, int y, int w, int h, int vic) {
        if (w <= 0 || h <= 0) return;
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(W, x + w);
        int y1 = Math.min(H, y + h);
        int c = vic & 15;
        for (int yy = y0; yy < y1; yy++) {
            int row = yy * W;
            for (int xx = x0; xx < x1; xx++) cells[row + xx] = c;
        }
    }

    private void text(Graphics2D g, int ox, int oy, int sx, int sy,
                      String s, int x, int y, int scale, int vic) {
        int c = vic & 15;
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            int bits = glyph(s.charAt(i));
            for (int row = 0; row < 7; row++) {
                int line = (bits >> (row * 5)) & 31;
                int py = y + row * scale;
                for (int col = 0; col < 5; col++) {
                    if (((line >> (4 - col)) & 1) == 0) continue;
                    int px = cx + col * scale;
                    for (int dy = 0; dy < scale; dy++) {
                        int yy = py + dy;
                        if (yy < 0 || yy >= H) continue;
                        for (int dx = 0; dx < scale; dx++) {
                            int xx = px + dx;
                            if (xx >= 0 && xx < W) cells[yy * W + xx] = c;
                        }
                    }
                }
            }
            cx += 6 * scale;
        }
    }

    private static int glyph(char ch) {
        if (ch >= 'a' && ch <= 'z') ch = (char) (ch - 32);
        Integer g = FONT.get(ch);
        return g == null ? 0 : g;
    }

    private static boolean readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) return false;
            off += n;
        }
        return true;
    }

    private static String bin(String env, String... candidates) {
        String fromEnv = System.getenv(env);
        if (fromEnv != null && new File(fromEnv).canExecute()) return fromEnv;
        for (String c : candidates) if (new File(c).canExecute()) return c;
        return candidates[0];
    }

    private static boolean truth(String json, String key) {
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) return false;
        int colon = json.indexOf(':', i);
        if (colon < 0) return false;
        String rest = json.substring(colon + 1).stripLeading();
        return rest.startsWith("true");
    }

    private static String str(String json, String key) {
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) return null;
        int colon = json.indexOf(':', i);
        if (colon < 0) return null;
        int q1 = json.indexOf('"', colon + 1);
        if (q1 < 0) return null;
        int q2 = q1 + 1;
        while (q2 < json.length()) {
            if (json.charAt(q2) == '"' && json.charAt(q2 - 1) != '\\') break;
            q2++;
        }
        if (q2 >= json.length()) return null;
        return json.substring(q1 + 1, q2);
    }

    private static List<File> splitFiles(String json) {
        List<File> out = new ArrayList<>();
        int i = json.indexOf("\"split\"");
        if (i < 0) return out;
        int lb = json.indexOf('[', i);
        int rb = json.indexOf(']', lb + 1);
        if (lb < 0 || rb < 0) return out;
        String body = json.substring(lb + 1, rb);
        int q = 0;
        while (q < body.length()) {
            int a = body.indexOf('"', q);
            if (a < 0) break;
            int b = body.indexOf('"', a + 1);
            if (b < 0) break;
            out.add(new File(body.substring(a + 1, b)));
            q = b + 1;
        }
        return out;
    }

    private static File fileOrNull(String path) {
        if (path == null || path.isBlank()) return null;
        return new File(path);
    }

    static final class GravityTake {
        boolean ok;
        String layout;
        String mediaName;
        File mix;
        List<File> split;
    }

    private static final java.util.Map<Character, Integer> FONT = new java.util.HashMap<>();

    static {
        put("A", ".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#");
        put("B", "####.", "#...#", "#...#", "####.", "#...#", "#...#", "####.");
        put("C", ".###.", "#...#", "#....", "#....", "#....", "#...#", ".###.");
        put("D", "####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####.");
        put("E", "#####", "#....", "#....", "####.", "#....", "#....", "#####");
        put("F", "#####", "#....", "#....", "####.", "#....", "#....", "#....");
        put("G", ".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###.");
        put("H", "#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#");
        put("I", "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####");
        put("J", "..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##..");
        put("K", "#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#");
        put("L", "#....", "#....", "#....", "#....", "#....", "#....", "#####");
        put("M", "#...#", "##.##", "#.#.#", "#...#", "#...#", "#...#", "#...#");
        put("N", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#");
        put("O", ".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.");
        put("P", "####.", "#...#", "#...#", "####.", "#....", "#....", "#....");
        put("Q", ".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#");
        put("R", "####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#");
        put("S", ".####", "#....", "#....", ".###.", "....#", "....#", "####.");
        put("T", "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..");
        put("U", "#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.");
        put("V", "#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#..");
        put("W", "#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#");
        put("X", "#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#");
        put("Y", "#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#..");
        put("Z", "#####", "....#", "...#.", "..#..", ".#...", "#....", "#####");
        put("0", ".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###.");
        put("1", "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###.");
        put("2", ".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####");
        put("3", "#####", "....#", "...#.", "..##.", "....#", "#...#", ".###.");
        put("4", "...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#.");
        put("5", "#####", "#....", "####.", "....#", "....#", "#...#", ".###.");
        put("6", ".###.", "#....", "#....", "####.", "#...#", "#...#", ".###.");
        put("7", "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#...");
        put("8", ".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###.");
        put("9", ".###.", "#...#", "#...#", ".####", "....#", "....#", ".###.");
        put(".", ".....", ".....", ".....", ".....", ".....", "..#..", "..#..");
        put(",", ".....", ".....", ".....", ".....", "..#..", "..#..", ".#...");
        put("!", "..#..", "..#..", "..#..", "..#..", ".....", "..#..", "..#..");
        put("?", ".###.", "#...#", "....#", "..##.", "..#..", ".....", "..#..");
        put("*", ".....", "#.#.#", ".###.", "#####", ".###.", "#.#.#", ".....");
        put("-", ".....", ".....", ".....", "#####", ".....", ".....", ".....");
        put("/", "....#", "....#", "...#.", "..#..", ".#...", "#....", "#....");
        put(":", ".....", "..#..", "..#..", ".....", "..#..", "..#..", ".....");
        put("#", ".#.#.", "#####", ".#.#.", ".#.#.", "#####", ".#.#.", ".#.#.");
        put("\"", ".#.#.", ".#.#.", ".#.#.", ".....", ".....", ".....", ".....");
        put("'", "..#..", "..#..", "..#..", ".....", ".....", ".....", ".....");
        put(" ", ".....", ".....", ".....", ".....", ".....", ".....", ".....");
    }

    private static void put(String ch, String... rows) {
        int bits = 0;
        for (int r = 0; r < 7; r++) {
            int line = 0;
            for (int c = 0; c < 5; c++) if (rows[r].charAt(c) == '#') line |= 1 << (4 - c);
            bits |= line << (r * 5);
        }
        FONT.put(ch.charAt(0), bits);
    }

    /**
     * A scan mode the part can run in.
     *
     * Video Seven VEGA (1987, 8-bit ISA, 256 KB DRAM, early Cirrus Logic) holds
     * 640×400 at 256 colors (256000 bytes) or 800×600 at 16 colors (240000 bytes).
     * 640×480 at 256 colors is 307200 bytes and does not fit that card.
     *
     * VBE 1.2, the path SciTech Display Doctor / UniVBE gave Tseng ET4000,
     * Trident 8900, Cirrus, and S3, standardizes 640×400 and 640×480. The
     * banked modes write a 64 KB window at A000h. UniVBE modes write a linear
     * framebuffer and do not touch the bank register.
     *
     * Scantronics / multi-sync: 320×200 and 640×400 are 70 Hz vertical and
     * 31.5 kHz horizontal. 320×200 is line-doubled (and pixel-doubled) by the
     * CRTC, so those bytes stay 320×200 in DRAM. 640×480 is 60 Hz at the same
     * 31.5 kHz. 800×600 on the VEGA is 56 Hz / 35.2 kHz, outside that pair.
     */
    /** One 30-second production. Chosen in the desktop menu before DEMO. */
    static final class Part {
        static final Part JEANS = new Part("jeans", "Great Jeans");
        static final Part MOONSHINE = new Part("moonshine", "Moonshine Racers");
        static final Part PLASMA = new Part("plasma", "XOR Plasma");
        static final Part[] ALL = { JEANS, MOONSHINE, PLASMA };

        final String id;
        final String label;

        Part(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override public String toString() {
            return label;
        }

        static Part byId(String id) {
            if (id == null) return null;
            for (Part part : ALL) if (part.id.equals(id)) return part;
            return null;
        }
    }

    static final class DisplayMode {
        static final int VEGA_VRAM = 256 * 1024;
        static final int SVGA_VRAM = 512 * 1024;
        static final int BANK = 64 * 1024;

        static final DisplayMode SCAN = new DisplayMode(
            "scan-320x200", "Scantronics", 320, 200, 640, 400, 256,
            VEGA_VRAM, true, 70, 31.5, true, true);
        static final DisplayMode VEGA_640 = new DisplayMode(
            "vega-640x400", "Video Seven VEGA", 640, 400, 640, 400, 256,
            VEGA_VRAM, true, 70, 31.5, false, false);
        static final DisplayMode VEGA_800 = new DisplayMode(
            "vega-800x600", "Video Seven VEGA", 800, 600, 800, 600, 16,
            VEGA_VRAM, true, 56, 35.2, false, false);
        static final DisplayMode VBE_400 = new DisplayMode(
            "vbe-640x400", "VBE 1.2", 640, 400, 640, 400, 256,
            SVGA_VRAM, true, 70, 31.5, false, false);
        static final DisplayMode VBE_480 = new DisplayMode(
            "vbe-640x480", "VBE 1.2", 640, 480, 640, 480, 256,
            SVGA_VRAM, true, 60, 31.5, false, false);
        static final DisplayMode UNIVBE_400 = new DisplayMode(
            "univbe-640x400", "UniVBE", 640, 400, 640, 400, 256,
            SVGA_VRAM, false, 70, 31.5, false, false);
        static final DisplayMode UNIVBE_480 = new DisplayMode(
            "univbe-640x480", "UniVBE", 640, 480, 640, 480, 256,
            SVGA_VRAM, false, 60, 31.5, false, false);
        static final DisplayMode[] ALL = {
            SCAN, VEGA_640, VEGA_800, VBE_400, VBE_480, UNIVBE_400, UNIVBE_480
        };

        final String id;
        final String card;
        final int vramW;
        final int vramH;
        final int scanW;
        final int scanH;
        final int colors;
        final int vramBytes;
        final boolean banked;
        final int vHz;
        final double hKhz;
        final boolean lineDoubled;
        final boolean pixelDoubled;

        DisplayMode(String id, String card, int vramW, int vramH, int scanW, int scanH,
                    int colors, int vramBytes, boolean banked, int vHz, double hKhz,
                    boolean lineDoubled, boolean pixelDoubled) {
            this.id = id;
            this.card = card;
            this.vramW = vramW;
            this.vramH = vramH;
            this.scanW = scanW;
            this.scanH = scanH;
            this.colors = colors;
            this.vramBytes = vramBytes;
            this.banked = banked;
            this.vHz = vHz;
            this.hKhz = hKhz;
            this.lineDoubled = lineDoubled;
            this.pixelDoubled = pixelDoubled;
        }

        int bytes() {
            int bpp = colors <= 16 ? 4 : 8;
            return vramW * vramH * bpp / 8;
        }

        boolean fits() {
            return bytes() <= vramBytes;
        }

        int frameMillis() {
            return Math.max(1, 1000 / vHz);
        }

        int banks() {
            return (bytes() + BANK - 1) / BANK;
        }

        DisplayMode next() {
            for (int i = 0; i < ALL.length; i++) {
                if (ALL[i] == this) return ALL[(i + 1) % ALL.length];
            }
            return SCAN;
        }

        String shortName() {
            return card + " " + (lineDoubled ? "320×200" : vramW + "×" + vramH);
        }

        /** Label for the desktop menu, chosen before DEMO starts. */
        public String menuLabel() {
            String size = lineDoubled ? "320×200" : vramW + "×" + vramH;
            String bios = "vbe-640x480".equals(id) ? "  101h" : "";
            return card + "  " + size + "  " + colors + "c  " + vHz + "Hz" + bios;
        }

        @Override public String toString() {
            return menuLabel();
        }

        String helpLine(int switches) {
            String access = banked ? "banked A000h" : "linear";
            String scan = lineDoubled ? "line-double" : "direct";
            return "  " + card + "  " + scan + "  "
                + (lineDoubled ? "320×200 → " + scanW + "×" + scanH : vramW + "×" + vramH)
                + "  " + colors + "c  " + vHz + "Hz  " + String.format("%.1f", hKhz) + "kHz  " + access
                + "  " + (bytes() / 1024) + "KB/" + (vramBytes / 1024) + "KB"
                + "  banks " + banks() + "  sw " + switches
                + ("vbe-640x480".equals(id) ? "  INT 10h 4F02/101h  rep movsd" : "")
                + "    ↑ ↓ raster    Space punch    Esc close";
        }

        static DisplayMode byId(String id) {
            if (id == null) return null;
            for (DisplayMode mode : ALL) if (mode.id.equals(id)) return mode;
            return null;
        }

        static String ids() {
            StringBuilder b = new StringBuilder();
            for (DisplayMode mode : ALL) {
                if (b.length() > 0) b.append('|');
                b.append(mode.id);
            }
            return b.toString();
        }
    }

    /**
     * 486 VESA mode 0x101, the same schedule as vesa486.c.
     * Backbuffer is 640×480×8 (307200 bytes). After vertical retrace the
     * frame is copied through the A000h window: four banks of 16384 dwords,
     * then bank 4 with the remaining 11264 dwords (45056 bytes).
     */
    static final class Vesa486 {
        static final int SCREEN_W = 640;
        static final int SCREEN_H = 480;
        static final int SCREEN_SIZE = SCREEN_W * SCREEN_H;
        static final int VESA_MODE = 0x101;
        static final int BANK_BYTES = 65536;
        static final int FULL_DWORDS = 16384;
        static final int LAST_DWORDS = 11264;
        static final int LAST_BYTES = LAST_DWORDS * 4;

        int currentBank = 0xFFFF;
        int switches;
        int vsyncs;
        final byte[] window = new byte[BANK_BYTES];
        final byte[] vga = new byte[SCREEN_SIZE];

        /** INT 10h AX=4F02. BIOS success is AX=004F. */
        boolean setVesaMode(int mode) {
            return mode == VESA_MODE || mode == 0x100;
        }

        /** INT 10h AX=4F05, window A, 64 KB granularity. Skips a repeat of the same bank. */
        void setVesaBank(int bank) {
            if (bank == currentBank) return;
            currentBank = bank;
            switches++;
        }

        void waitVsync() {
            vsyncs++;
        }

        void flip(byte[] backbuffer) {
            if (backbuffer == null || backbuffer.length < SCREEN_SIZE) {
                throw new IllegalArgumentException("backbuffer needs " + SCREEN_SIZE + " bytes");
            }
            int offset = 0;
            waitVsync();
            for (int bank = 0; bank < 4; bank++) {
                setVesaBank(bank);
                fastMemcpy32(window, backbuffer, offset, FULL_DWORDS);
                System.arraycopy(window, 0, vga, offset, BANK_BYTES);
                offset += BANK_BYTES;
            }
            setVesaBank(4);
            fastMemcpy32(window, backbuffer, offset, LAST_DWORDS);
            System.arraycopy(window, 0, vga, offset, LAST_BYTES);
        }

        /** rep movsd. Copies dwords from srcOff into the start of the VGA window. */
        static void fastMemcpy32(byte[] dst, byte[] src, int srcOff, int dwords) {
            System.arraycopy(src, srcOff, dst, 0, dwords * 4);
        }

        /** The example loop: *ptr++ = (x + frame) ^ (y + frame) across 640×480. */
        static void xorPlasma(byte[] buf, int frame) {
            int i = 0;
            for (int y = 0; y < SCREEN_H; y++) {
                int yf = y + frame;
                for (int x = 0; x < SCREEN_W; x++) buf[i++] = (byte) ((x + frame) ^ yf);
            }
        }
    }

    /** 64 KB bank window at A000h, or a flat UniVBE pointer, into card DRAM. */
    static final class Framebuffer {
        final DisplayMode mode;
        final byte[] ram;
        final byte[] window = new byte[DisplayMode.BANK];
        final BufferedImage image;
        final int[] rgb;
        int bank = -1;
        int switches;
        int plasmaFrame;
        boolean plasma;
        final Vesa486 vesa;

        Framebuffer(DisplayMode mode) {
            if (!mode.fits()) {
                throw new IllegalArgumentException(mode.id + " needs " + mode.bytes()
                    + " bytes; card has " + mode.vramBytes);
            }
            this.mode = mode;
            this.ram = new byte[mode.bytes()];
            this.image = new BufferedImage(mode.scanW, mode.scanH, BufferedImage.TYPE_INT_RGB);
            this.rgb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            this.vesa = mode == DisplayMode.VBE_480 ? new Vesa486() : null;
            if (vesa != null && !vesa.setVesaMode(Vesa486.VESA_MODE)) {
                throw new IllegalArgumentException("INT 10h AX=4F02 BX=101h failed");
            }
        }

        void present(int[] cells, int border) {
            present(cells, border, false);
        }

        void present(int[] cells, int border, boolean plasmaPart) {
            bank = -1;
            switches = 0;
            plasma = plasmaPart;
            int b = border & 15;
            if (plasma && vesa != null) {
                Vesa486.xorPlasma(ram, plasmaFrame++);
                for (int i = 0; i < ram.length; i++) rgb[i] = PLASMA[ram[i] & 255];
                stampRaster(cells);
                vesa.switches = 0;
                vesa.flip(ram);
                switches = vesa.switches;
                bank = vesa.currentBank;
                return;
            }
            Arrays.fill(rgb, VIC[b].getRGB());
            if (mode.colors <= 16) Arrays.fill(ram, (byte) (b * 0x11));
            else Arrays.fill(ram, (byte) b);
            if (mode.pixelDoubled) {
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) putPixel(x, y, cells[y * W + x]);
                }
                expandDoubled();
            } else if (mode.vramW == 800) {
                for (int y = 0; y < mode.vramH; y++) {
                    int sy = y * H / mode.vramH;
                    for (int x = 0; x < mode.vramW; x++) {
                        int sx = x * W / mode.vramW;
                        putPixel(x, y, cells[sy * W + sx]);
                    }
                }
            } else if (mode.vramH == 480) {
                int top = (mode.vramH - 400) / 2;
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) {
                        int c = cells[y * W + x];
                        int dx = x * 2;
                        int dy = top + y * 2;
                        putPixel(dx, dy, c);
                        putPixel(dx + 1, dy, c);
                        putPixel(dx, dy + 1, c);
                        putPixel(dx + 1, dy + 1, c);
                    }
                }
            } else {
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) {
                        int c = cells[y * W + x];
                        int dx = x * 2;
                        int dy = y * 2;
                        putPixel(dx, dy, c);
                        putPixel(dx + 1, dy, c);
                        putPixel(dx, dy + 1, c);
                        putPixel(dx + 1, dy + 1, c);
                    }
                }
            }
            if (!plasma) darkenOddScanlines();
            if (vesa != null) {
                vesa.switches = 0;
                vesa.flip(ram);
                switches = vesa.switches;
                bank = vesa.currentBank;
            }
        }

        void putPixel(int x, int y, int vic) {
            if (x < 0 || y < 0 || x >= mode.vramW || y >= mode.vramH) return;
            int index = vic >= 256 ? 255 : vic & (mode.colors <= 16 ? 15 : 255);
            int pixel = y * mode.vramW + x;
            if (mode.colors <= 16) {
                int byteOff = pixel >> 1;
                int shift = (pixel & 1) == 0 ? 4 : 0;
                int cur = ram[byteOff] & 0xFF;
                int next = (cur & ~(0xF << shift)) | ((index & 0xF) << shift);
                writeByte(byteOff, next);
            } else {
                writeByte(pixel, index & 0xFF);
            }
            if (!mode.pixelDoubled) rgb[y * mode.scanW + x] = shown(vic);
        }

        private int shown(int index) {
            if (!plasma) return VIC[index & 15].getRGB();
            if (index >= 257) return 0xFFFFFF;
            if (index == 256) return 0xFFFF00;
            return PLASMA[index & 255];
        }

        private void stampRaster(int[] cells) {
            int top = (mode.vramH - 400) / 2;
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    int c = cells[y * W + x];
                    if (c < 256) continue;
                    int color = shown(c);
                    int dx = x * 2;
                    int dy = top + y * 2;
                    paintStamp(dx, dy, color);
                    paintStamp(dx + 1, dy, color);
                    paintStamp(dx, dy + 1, color);
                    paintStamp(dx + 1, dy + 1, color);
                }
            }
        }

        private void paintStamp(int x, int y, int color) {
            if (x < 0 || y < 0 || x >= mode.vramW || y >= mode.vramH) return;
            ram[y * mode.vramW + x] = (byte) (color == 0xFFFFFF ? 255 : 254);
            rgb[y * mode.scanW + x] = color;
        }

        private void writeByte(int byteOff, int value) {
            if (byteOff < 0 || byteOff >= ram.length) return;
            if (mode.banked && vesa == null) {
                int next = byteOff >>> 16;
                if (next != bank) {
                    bank = next;
                    switches++;
                }
                window[byteOff & (DisplayMode.BANK - 1)] = (byte) value;
            }
            ram[byteOff] = (byte) value;
        }

        private void expandDoubled() {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    int index = ram[y * W + x] & 0xFF;
                    int color = VIC[index & 15].getRGB();
                    int dx = x * 2;
                    int dy = y * 2;
                    rgb[dy * mode.scanW + dx] = color;
                    rgb[dy * mode.scanW + dx + 1] = color;
                    rgb[(dy + 1) * mode.scanW + dx] = color;
                    rgb[(dy + 1) * mode.scanW + dx + 1] = color;
                }
            }
        }

        private void darkenOddScanlines() {
            for (int y = 1; y < mode.scanH; y += 2) {
                int row = y * mode.scanW;
                for (int x = 0; x < mode.scanW; x++) {
                    int p = rgb[row + x];
                    int r = ((p >> 16) & 0xFF) * 5 / 8;
                    int g = ((p >> 8) & 0xFF) * 5 / 8;
                    int b = (p & 0xFF) * 5 / 8;
                    rgb[row + x] = (r << 16) | (g << 8) | b;
                }
            }
        }
    }

    private static final int[] PLASMA = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int band = (i & 31) * 8;
            int r = (i & 64) == 0 ? band / 3 : band;
            int g = (i & 128) == 0 ? band / 2 : band;
            int b = band;
            PLASMA[i] = (r << 16) | (g << 8) | b;
        }
    }

    private static final Color[] VIC = {
        new Color(0x000000), new Color(0xFFFFFF), new Color(0x880000), new Color(0xAAFFEE),
        new Color(0xCC44CC), new Color(0x00CC55), new Color(0x0000AA), new Color(0xEEEE77),
        new Color(0xDD8855), new Color(0x664400), new Color(0xFF7777), new Color(0x333333),
        new Color(0x777777), new Color(0xAAFF66), new Color(0x0088FF), new Color(0xBBBBBB)
    };

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--self-test".equals(args[0])) {
            System.exit(selfTest());
        }
        if (args.length < 1 || args.length > 2) {
            System.err.println("usage: java DemosceneEngine <media-file> [" + DisplayMode.ids() + "]");
            System.exit(2);
        }
        DisplayMode chosen = DisplayMode.SCAN;
        if (args.length == 2) {
            chosen = DisplayMode.byId(args[1]);
            if (chosen == null) {
                System.err.println("unknown mode. " + DisplayMode.ids());
                System.exit(2);
            }
        }
        DisplayMode mode = chosen;
        SwingUtilities.invokeLater(() -> {
            String msg = open(null, args[0], mode);
            System.out.println(msg);
            if (msg.startsWith("DEMO:")) System.exit(1);
        });
    }

    private static int selfTest() throws Exception {
        int y0 = targetY(0.2f, 0.2f, 1);
        int y1 = targetY(1f, 0f, 20);
        int y2 = targetY(0f, 1f, 20);
        if (y0 < 22 || y0 > 178 || y1 <= y0 || y2 >= y0) {
            System.err.println("targetY failed " + y0 + " " + y1 + " " + y2);
            return 1;
        }
        if (windowHalf(1) <= windowHalf(20)) {
            System.err.println("window does not tighten");
            return 1;
        }
        File dir = Files.createTempDirectory("jeanscene").toFile();
        File media = new File(dir, "take.wav");
        Files.writeString(media.toPath(), "x");
        File mix = new File(dir, "mix.wav");
        Files.writeString(mix.toPath(), "mix");
        File fl = new File(dir, "FL.wav");
        File fr = new File(dir, "FR.wav");
        String json = "{\"ok\":true,\"layout\":\"stereo\",\"mix\":\"" + mix.getAbsolutePath()
            + "\",\"split\":[\"" + fl.getAbsolutePath() + "\",\"" + fr.getAbsolutePath() + "\"]}";
        Files.writeString(new File(media.getAbsolutePath() + ".gravity.json").toPath(), json);
        GravityTake take = resolve(media);
        if (take == null || !take.ok || !mix.equals(take.mix) || take.split.size() != 2) {
            System.err.println("resolve failed");
            return 1;
        }
        File real = new File(System.getProperty("user.home"),
            "Downloads/direct-h264-AK8s3iqL99c.mp4");
        if (real.isFile()) {
            GravityTake live = resolve(real);
            if (live == null || !live.ok || live.mix == null || !live.mix.isFile()) {
                System.err.println("live gravity sidecar failed");
                return 1;
            }
            System.out.println("live mix " + live.mix.getName() + " " + live.layout);
        }
        if (Part.byId("moonshine") != Part.MOONSHINE || Part.byId("jeans") != Part.JEANS
            || Part.byId("plasma") != Part.PLASMA) {
            System.err.println("parts");
            return 1;
        }
        if (!displaySelfTest()) return 1;
        System.out.println("DemosceneEngine: self-test passed");
        return 0;
    }

    private static boolean displaySelfTest() {
        if (!DisplayMode.SCAN.lineDoubled || !DisplayMode.SCAN.pixelDoubled
            || DisplayMode.SCAN.vHz != 70 || DisplayMode.SCAN.hKhz != 31.5
            || DisplayMode.SCAN.bytes() != 320 * 200) {
            System.err.println("scan-320x200 timing");
            return false;
        }
        if (DisplayMode.VEGA_640.colors != 256 || DisplayMode.VEGA_640.bytes() != 256000
            || !DisplayMode.VEGA_640.fits() || DisplayMode.VEGA_640.vHz != 70
            || DisplayMode.VEGA_640.hKhz != 31.5 || !DisplayMode.VEGA_640.banked) {
            System.err.println("vega 640x400");
            return false;
        }
        if (DisplayMode.VEGA_800.colors != 16 || DisplayMode.VEGA_800.bytes() != 240000
            || !DisplayMode.VEGA_800.fits() || DisplayMode.VEGA_800.vHz != 56) {
            System.err.println("vega 800x600");
            return false;
        }
        DisplayMode tooBig = new DisplayMode(
            "vega-640x480", "Video Seven VEGA", 640, 480, 640, 480, 256,
            DisplayMode.VEGA_VRAM, true, 60, 31.5, false, false);
        if (tooBig.fits() || tooBig.bytes() != 307200) {
            System.err.println("256KB VEGA must refuse 640x480x256");
            return false;
        }
        try {
            new Framebuffer(tooBig);
            System.err.println("unfit framebuffer was constructed");
            return false;
        } catch (IllegalArgumentException expected) {
        }
        if (DisplayMode.VBE_400.vHz != 70 || DisplayMode.VBE_480.vHz != 60
            || DisplayMode.VBE_400.hKhz != 31.5 || DisplayMode.VBE_480.hKhz != 31.5
            || !DisplayMode.VBE_400.banked || !DisplayMode.VBE_480.banked
            || !DisplayMode.VBE_480.fits()) {
            System.err.println("vbe timings");
            return false;
        }
        if (DisplayMode.UNIVBE_400.banked || DisplayMode.UNIVBE_480.banked
            || DisplayMode.UNIVBE_480.vHz != 60) {
            System.err.println("univbe linear");
            return false;
        }
        Framebuffer banked = new Framebuffer(DisplayMode.VBE_400);
        banked.putPixel(0, 0, 1);
        int afterFirst = banked.switches;
        banked.putPixel(256, 102, 2);
        if (banked.switches != afterFirst + 1 || (banked.ram[65536] & 0xFF) != 2) {
            System.err.println("bank switch " + banked.switches + " ram " + (banked.ram[65536] & 0xFF));
            return false;
        }
        Framebuffer linear = new Framebuffer(DisplayMode.UNIVBE_480);
        linear.putPixel(0, 0, 1);
        linear.putPixel(256, 102, 2);
        if (linear.switches != 0 || (linear.ram[65536] & 0xFF) != 2) {
            System.err.println("linear framebuffer switched banks");
            return false;
        }
        if (Vesa486.SCREEN_SIZE != 307200 || Vesa486.VESA_MODE != 0x101
            || 4 * Vesa486.FULL_DWORDS * 4 + Vesa486.LAST_BYTES != 307200) {
            System.err.println("mode 101h size");
            return false;
        }
        Framebuffer mode101 = new Framebuffer(DisplayMode.VBE_480);
        mode101.ram[0] = 1;
        mode101.ram[65536] = 2;
        mode101.ram[262144] = 3;
        mode101.ram[307199] = 4;
        mode101.vesa.flip(mode101.ram);
        if (mode101.vesa.switches != 5 || mode101.vesa.vsyncs != 1 || mode101.vesa.currentBank != 4
            || mode101.vesa.vga[0] != 1 || mode101.vesa.vga[65536] != 2
            || mode101.vesa.vga[262144] != 3 || mode101.vesa.vga[307199] != 4) {
            System.err.println("flip_buffer " + mode101.vesa.switches + " bank " + mode101.vesa.currentBank);
            return false;
        }
        byte[] plasma = new byte[Vesa486.SCREEN_SIZE];
        Vesa486.xorPlasma(plasma, 3);
        if ((plasma[1] & 0xFF) != ((1 + 3) ^ 3) || (plasma[640] & 0xFF) != (3 ^ (1 + 3))) {
            System.err.println("xor plasma");
            return false;
        }
        Framebuffer vga = new Framebuffer(DisplayMode.SCAN);
        vga.putPixel(0, 0, 1);
        vga.putPixel(319, 199, 4);
        if (vga.switches > 1 || vga.ram.length != 64000) {
            System.err.println("line-doubled 320x200 left one bank");
            return false;
        }
        Framebuffer vega16 = new Framebuffer(DisplayMode.VEGA_800);
        vega16.putPixel(0, 0, 1);
        vega16.putPixel(1, 0, 2);
        if ((vega16.ram[0] & 0xFF) != 0x12) {
            System.err.println("4bpp pack " + (vega16.ram[0] & 0xFF));
            return false;
        }
        int[] cells = new int[W * H];
        cells[W + 1] = 14;
        Framebuffer shown = new Framebuffer(DisplayMode.SCAN);
        shown.present(cells, 6);
        if (shown.image.getWidth() != 640 || shown.image.getHeight() != 400) {
            System.err.println("scanout size");
            return false;
        }
        System.out.println("modes " + DisplayMode.ids());
        return true;
    }
}
