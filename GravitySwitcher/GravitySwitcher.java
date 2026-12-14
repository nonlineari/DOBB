/*
 * GravitySwitcher — separate network-planning applet.
 * Same TerminalConstruction pattern as NLS Records financial terminal:
 * catalog of utilities, diagram → Centre Path Transfer, case levers, NNLR, ledger.
 * Writes ~/.config/gravity-desktop/env so GravityDesktop / Serve / yt-dlp follow.
 */
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.metal.DefaultMetalTheme;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnixDomainSocketAddress;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class GravitySwitcher {
    /** Same Visualist skin as GravityDesktop (visual_language_animation.svg). */
    static final Color BG = new Color(0x09, 0x09, 0x0f);
    static final Color PANEL = new Color(0x16, 0x1a, 0x2a);
    static final Color FIELD = new Color(0x0b, 0x10, 0x20);
    static final Color ACCENT = new Color(0x9b, 0xe7, 0xff);
    static final Color TEXT = new Color(0xe6, 0xf6, 0xff);
    static final Color MUTED = new Color(0x98, 0xb7, 0xc7);
    static final Color OK = new Color(0x5a, 0xe0, 0xd0);
    static final Color BTN = new Color(0x1a, 0x25, 0x40);
    static final Color LINE = new Color(0x22, 0x2a, 0x3a);
    static final Color METAL = PANEL;
    static final Color METAL_LO = BTN;
    static final Color TITLEBAR = BG;
    static final Color TITLEFG = TEXT;
    static final Color INK = TEXT;
    static final Color INK_SOFT = MUTED;
    static final Color FOREST = OK;
    static final Color ERR = new Color(0xe8, 0x5a, 0x6a);

    static final File ENV = new File(System.getProperty("user.home"), ".config/gravity-desktop/env");
    static final File LOG = new File(System.getProperty("user.home"), ".local/share/nls-video/switch-log.jsonl");
    static final File HMAC_KEY = new File(System.getProperty("user.home"), ".config/gravity-desktop/switcher-hmac");
    static final File PID = new File(System.getProperty("user.home"), ".config/gravity-desktop/switcher.pid");
    static final Set<String> SECRET_ENV = new HashSet<>(Arrays.asList(
        "GRAVITY_COOKIES_FILE", "GRAVITY_COOKIES_BROWSER", "PASSWORD", "TOKEN", "SECRET",
        "GRAVITY_SSH_PASS", "OPENAI_API_KEY", "XAI_API_KEY"));

    /** iama.cc/section9 — the single unit is section9. Nine plates, each geometry. */
    static final String SECTION = "section9";
    static final String REPRESENTATION = "geometry";
    static final String[][] SECTION9 = {
        {"01", "interface", "Visualist interface"},
        {"02", "inject", "Music during play"},
        {"03", "chat", "AI bot chat"},
        {"04", "game", "Gaming surface"},
        {"05", "nlsar", "NLSAR node"},
        {"06", "cim", "A priori CIM"},
        {"07", "format", "TheFormat · token"},
        {"08", "noise", "Noise · IoT · signaling"},
        {"09", "shadow", "Shadow pager"},
    };

    static final String[][] SKUS = {
        {"PATH-INET", "HKG/direct", "WAN+LAN enp", "internet", "Default YouTube / GIF. Form follows ISP."},
        {"PATH-VPN-S", "Surfshark WG", "surfshark_wg", "vpn", "Official Surfshark client. Opt-in only. Datacenter 403 on YouTube. Astrill is not a pipeline path."},
        {"PATH-TOR", "System Tor onion", "SOCKS :9050", "tor", "Not Brave. .onion / OSINT. YouTube often 403."},
        {"PATH-I2P", "I2P garlic", ":4444 / :4447", "i2p", "Eepsites only — no YouTube outproxy."},
        {"PATH-SSH", "SSH VPS SOCKS", "socks5 :1080", "ssh", "Preferred hop for YouTube vs Surfshark."},
        {"PATH-TS", "Tailscale", "tailscale0", "tailscale", "Mesh address on tailscale0. Not a SOCKS proxy and not stacked with Astrill."},
        {"PATH-FW", "Firewall", "ufw", "firewall", "ON starts ufw, OFF stops it. Does not edit nft or iptables rules."},
        {"PATH-HZ", "Horizons TLS", "telnet 6775 or 6770", "stunnel", "NASA JPL Horizons. The client file is Documents/horizons_stunnel_client.conf. Pick 6775 or 6770, then turn Horizons on. telnet localhost on that port. TLS goes to ssd.jpl.nasa.gov:6770."},
        {"PATH-SEC", "LEN audit", "HMAC-SHA256 + 0600", "security", "PGP-style integrity. Firewall UIDC. No stacked VPN. System Tor ≠ Brave."},
    };

    static final String UI_FAMILY = "Helvetica Neue";
    /** Design size the point sizes below were written for. Resize scales from here. */
    static final int DESIGN_W = 980;
    static final int DESIGN_H = 720;

    JFrame frame;
    JLabel status, verdict, bootPct;
    float uiScale = 1f;
    boolean scaleReady;
    JTabbedPane tabs;
    JTable catalog;
    JTable section9;
    JTextArea diagram, nnlr, ledger, security;
    JComboBox<String> pathBox, providerBox, hzPortBox;
    JLabel hzTelnet;
    JCheckBox lockCheck, wanCheck;
    JButton onOffBtn;
    JButton vpnTrig, torTrig, i2pTrig, sshTrig, tsTrig, fwTrig, hzTrig;
    JLabel antiStatus;
    JTextArea antiReport;
    JTextField apr12Path;
    JButton apr12Trig;
    JTextArea apr12Log;
    volatile Process apr12Proc;
    static final int ANTI_PORT = 8767;
    volatile Process stunnelProc;
    /** Runtime file stunnel is started with. The service block is the attached JPL file. */
    static final File STUNNEL_CONF = new File(System.getProperty("user.home"), ".config/stunnel/gravity-horizons.conf");
    /** Official client file from https://ssd.jpl.nasa.gov/ftp/ssd/horizons_stunnel_client.conf */
    static final File JPL_STUNNEL_CONF = new File(System.getProperty("user.home"), "Documents/horizons_stunnel_client.conf");
    static final File JPL_STUNNEL_INSTALLED = new File(System.getProperty("user.home"), ".config/stunnel/horizons_stunnel_client.conf");
    volatile boolean triggerBusy;
    String triggerNote = "";
    String pendingSshHost = "";
    volatile Process sshSocksProc;
    static final String SSH_PROXY = "socks5://127.0.0.1:1080";
    static final File SSH_LOG = new File(System.getProperty("user.home"), ".local/share/gravity-ssh-socks.log");
    boolean armed;
    Probe probe = new Probe();
    NNLR model = new NNLR();

    public static void main(String[] args) {
        MetalLookAndFeel.setCurrentTheme(new VisualistTheme());
        try { UIManager.setLookAndFeel(new MetalLookAndFeel()); } catch (Exception ignore) {}
        SwingUtilities.invokeLater(() -> new GravitySwitcher().show());
    }

    void boot() {
        JWindow splash = new JWindow();
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(METAL);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ACCENT, 1),
            new EmptyBorder(16, 20, 16, 20)));
        JLabel head = new JLabel("GravitySwitcherApplet");
        head.setOpaque(true);
        head.setBackground(TITLEBAR);
        head.setForeground(TITLEFG);
        face(head, Font.PLAIN, 12);
        head.setBorder(new EmptyBorder(4, 8, 4, 8));
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        JLabel kicker = new JLabel("NLS Research · Hong Kong");
        face(kicker, Font.PLAIN, 10);
        kicker.setForeground(INK_SOFT);
        JLabel title = new JLabel("Gravity Switcher");
        face(title, Font.BOLD, 22);
        title.setForeground(INK);
        JLabel sub = new JLabel("Network Case Terminal — same construction as financial planning");
        face(sub, Font.PLAIN, 12);
        sub.setForeground(INK_SOFT);
        JLabel load = new JLabel("Loading TerminalConstruction.class");
        face(load, Font.PLAIN, 11);
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setValue(8);
        bar.setForeground(ACCENT);
        bar.setBackground(FIELD);
        bootPct = new JLabel("NLS Visualist · 8%");
        face(bootPct, Font.PLAIN, 10);
        bootPct.setForeground(INK_SOFT);
        JLabel click = new JLabel("Click to enter");
        face(click, Font.PLAIN, 12);
        click.setForeground(INK_SOFT);
        for (JComponent c : new JComponent[]{kicker, title, sub, load, bar, bootPct, click}) {
            c.setAlignmentX(Component.CENTER_ALIGNMENT);
            body.add(c);
            body.add(Box.createVerticalStrut(6));
        }
        card.add(head, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        splash.add(card);
        splash.setSize(480, 320);
        splash.setLocationRelativeTo(null);
        splash.setAlwaysOnTop(true);
        splash.setVisible(true);
        final boolean[] opened = {false};
        Runnable enter = () -> {
            if (opened[0]) return;
            opened[0] = true;
            splash.dispose();
            show();
        };
        javax.swing.Timer t = new javax.swing.Timer(80, null);
        t.addActionListener(e -> {
            int v = Math.min(100, bar.getValue() + 8);
            bar.setValue(v);
            bootPct.setText("NLS Visualist · " + v + "%");
            if (v >= 100) {
                t.stop();
                enter.run();
            }
        });
        t.start();
        splash.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                t.stop();
                enter.run();
            }
        });
    }

    void show() {
        frame = new JFrame("Gravity Switcher · TerminalConstruction");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { shutdownNormal(); }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(() -> restoreNormal(false)));
        frame.setSize(DESIGN_W, DESIGN_H);
        frame.setMinimumSize(new Dimension(640, 420));
        frame.setLocationRelativeTo(null);
        frame.setAlwaysOnTop(true);
        frame.getContentPane().setBackground(BG);

        JPanel titlebar = new JPanel(new GridBagLayout());
        titlebar.setBackground(BG);
        titlebar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, ACCENT));
        JLabel tl = new JLabel("  GravitySwitcherApplet  ·  network planning = financial planning");
        tl.setForeground(TITLEFG);
        face(tl, Font.PLAIN, 12);
        // A JLabel's minimum size is its text width, which stops the title bar from shrinking.
        tl.setMinimumSize(new Dimension(48, 1));
        onOffBtn = new JButton("OFF");
        face(onOffBtn, Font.BOLD, 14);
        onOffBtn.setToolTipText("ON = GravityDesktop follows this applet. OFF / close = HKG/direct, VPN unchecked, lock released.");
        onOffBtn.addActionListener(e -> toggleArmed());
        paintOnOff();
        status = new JLabel("probing…  ");
        status.setForeground(TITLEFG);
        face(status, Font.PLAIN, 11);
        status.setMinimumSize(new Dimension(0, 1));
        GridBagConstraints hg = new GridBagConstraints();
        hg.gridx = 0;
        hg.weightx = 1;
        hg.fill = GridBagConstraints.HORIZONTAL;
        hg.anchor = GridBagConstraints.WEST;
        hg.insets = new Insets(4, 4, 4, 8);
        titlebar.add(tl, hg);
        hg.gridx = 1;
        hg.weightx = 0;
        hg.fill = GridBagConstraints.NONE;
        titlebar.add(status, hg);
        hg.gridx = 2;
        hg.insets = new Insets(4, 4, 4, 8);
        titlebar.add(onOffBtn, hg);

        tabs = new JTabbedPane();
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.setOpaque(true);
        tabs.setBackground(BG);
        tabs.setForeground(TEXT);
        face(tabs, Font.PLAIN, 12);
        tabs.addTab("Diagram", wrap(diagram = area(
            "Terminal construction — click a catalog row or Case path.\n"
            + "Packets: WAN/LAN → Centre Path Transfer (same as Centre Net Transfer).\n")));
        tabs.addTab("Catalog", catalogPane());
        tabs.addTab("Section 9", section9Pane());
        tabs.addTab("Case", casePane());
        tabs.addTab("Anti-agency", antiAgencyPane());
        tabs.addTab("APR12", apr12Pane());
        tabs.addTab("NNLR", wrap(nnlr = area("NNLR — ordinary least squares + 1-hidden neuronet LR\n")));
        tabs.addTab("Security", wrap(security = area("LEN · firewall · HMAC · file mode\n")));
        tabs.addTab("Ledger", wrap(ledger = area("switch-log.jsonl\n")));

        verdict = new JLabel(" Verdict: HOLD DIRECT ");
        verdict.setOpaque(true);
        verdict.setBackground(PANEL);
        verdict.setForeground(ACCENT);
        face(verdict, Font.BOLD, 13);
        verdict.setBorder(new EmptyBorder(6, 10, 6, 10));

        frame.add(titlebar, BorderLayout.NORTH);
        frame.add(tabs, BorderLayout.CENTER);
        frame.add(verdict, BorderLayout.SOUTH);
        frame.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { applyScale(); }
        });
        frame.setVisible(true);
        SwingUtilities.invokeLater(this::applyScale);
        frame.toFront();
        frame.requestFocus();
        javax.swing.Timer dropTop = new javax.swing.Timer(2500, e -> frame.setAlwaysOnTop(false));
        dropTop.setRepeats(false);
        dropTop.start();

        model.trainSynthetic();
        clearAstrillFromPipeline();
        requestRefresh();
        new javax.swing.Timer(2500, e -> requestRefresh()).start();
    }

    JPanel wrap(JComponent c) {
        JScrollPane sp = new JScrollPane(c);
        sp.getViewport().setBackground(FIELD);
        sp.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        sp.getVerticalScrollBar().setBackground(BG);
        sp.getHorizontalScrollBar().setBackground(BG);
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BG);
        p.setBorder(new EmptyBorder(8, 8, 8, 8));
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    JTextArea area(String t) {
        JTextArea a = new JTextArea(t);
        face(a, Font.PLAIN, 12);
        a.setEditable(false);
        a.setBackground(FIELD);
        a.setForeground(TEXT);
        a.setCaretColor(ACCENT);
        a.setSelectionColor(ACCENT);
        a.setSelectedTextColor(BG);
        a.setBorder(new EmptyBorder(8, 8, 8, 8));
        return a;
    }

    JPanel catalogPane() {
        String[] cols = {"Cat", "Title", "Lane", "Live", "IP"};
        DefaultTableModel m = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        catalog = new JTable(m);
        face(catalog, Font.PLAIN, 12);
        catalog.setRowHeight(22);
        catalog.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        catalog.setFillsViewportHeight(true);
        skinTable(catalog);
        catalog.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        catalog.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int r = catalog.getSelectedRow();
            if (r < 0 || pathBox == null) return;
            String lane = String.valueOf(catalog.getValueAt(r, 2));
            for (int i = 0; i < pathBox.getItemCount(); i++) {
                if (lane.equals(String.valueOf(pathBox.getItemAt(i)))) {
                    pathBox.setSelectedItem(lane);
                    break;
                }
            }
        });
        catalog.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() < 2) return;
                int r = catalog.rowAtPoint(e.getPoint());
                if (r < 0) return;
                String lane = String.valueOf(catalog.getValueAt(r, 2));
                if ("internet".equals(lane) || "security".equals(lane)) return;
                triggerLane(lane);
            }
        });
        return wrap(catalog);
    }

    JPanel section9Pane() {
        String[] cols = {"N", "Id", "Title", "Represents", "Live", "IP"};
        DefaultTableModel m = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        section9 = new JTable(m);
        face(section9, Font.PLAIN, 12);
        section9.setRowHeight(22);
        section9.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        section9.setFillsViewportHeight(true);
        skinTable(section9);
        section9.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JPanel p = wrap(section9);
        JLabel note = new JLabel("  section9  ·  iama.cc/section9  ·  one unit of 9  ·  each plate represents geometry");
        face(note, Font.PLAIN, 12);
        note.setForeground(INK_SOFT);
        note.setBorder(new EmptyBorder(0, 4, 6, 4));
        p.add(note, BorderLayout.SOUTH);
        return p;
    }

    static boolean section9Ok() {
        if (!"section9".equals(SECTION) || SECTION9.length != 9) return false;
        for (String[] plate : SECTION9) {
            if (plate.length != 3 || plate[0].isBlank() || plate[1].isBlank()) return false;
        }
        return "geometry".equals(REPRESENTATION);
    }

    JComponent casePane() {
        JPanel p = new FormPanel();
        p.setBackground(PANEL);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 8, 4, 8);
        g.anchor = GridBagConstraints.WEST;
        pathBox = new JComboBox<>(new String[]{"internet", "vpn", "tor", "i2p", "ssh", "tailscale"});
        providerBox = new JComboBox<>(new String[]{"auto", "surfshark"});
        providerBox.setToolTipText("Astrill is not a pipeline path. auto uses Surfshark only when that tunnel is the one up.");
        lockCheck = new JCheckBox("When ON, GravityDesktop / Serve / yt-dlp follow this applet", false);
        wanCheck = new JCheckBox("WAN overlay (else LAN-only)", true);
        lockCheck.setOpaque(true);
        wanCheck.setOpaque(true);
        lockCheck.setBackground(PANEL);
        wanCheck.setBackground(PANEL);
        lockCheck.setForeground(TEXT);
        wanCheck.setForeground(TEXT);
        JButton apply = new JButton("Apply path → Centre Path Transfer");
        apply.addActionListener(e -> {
            if (!armed) toggleArmed();
            else applyPath();
        });
        JButton offBtn = new JButton("OFF — restore HKG/direct (system normal)");
        offBtn.addActionListener(e -> setArmed(false));
        JButton gravityBtn = new JButton("gravity-server ON");
        gravityBtn.setToolTipText("Switcher → GravityDesktop → gravity-serve binds :4242");
        gravityBtn.addActionListener(e -> requestGravityServer());
        JPanel trig = new JPanel(new GridLayout(0, 3, 6, 6));
        trig.setOpaque(false);
        vpnTrig = laneButton("vpn", "ON uses the Surfshark client tunnel (surfshark_wg). If that tunnel is down, the Surfshark window opens so you can connect. OFF disconnects it. Does not start Astrill or the manual OpenVPN profile.");
        torTrig = laneButton("tor", "ON starts the tor unit (SOCKS :9050). OFF stops that unit.");
        i2pTrig = laneButton("i2p", "ON sets the I2P route in GravityDesktop. OFF stops i2pd when that unit exists.");
        sshTrig = laneButton("ssh", "ON asks for user@host on another computer and opens ssh -D 127.0.0.1:1080. OFF stops that tunnel. Downloads, curl, and the browser then use socks5://127.0.0.1:1080.");
        tsTrig = laneButton("tailscale", "ON runs tailscale up. OFF runs tailscale down. Closing this applet does not run tailscale down.");
        fwTrig = laneButton("fw", "ON starts ufw. OFF stops the ufw unit. Does not edit nft or iptables rules.");
        hzTrig = laneButton("stunnel", horizonsTip());
        for (JButton b : new JButton[]{vpnTrig, torTrig, i2pTrig, sshTrig, tsTrig, fwTrig, hzTrig}) trig.add(b);
        hzPortBox = new JComboBox<>(new String[]{"6775", "6770"});
        hzPortBox.setSelectedItem("6775");
        hzPortBox.setToolTipText("Choosing a port does not start stunnel. 6775 and 6770 are the local telnet ports. TLS still connects to ssd.jpl.nasa.gov:6770.");
        hzPortBox.addActionListener(e -> {
            if (hzTelnet != null) hzTelnet.setText(horizonsTelnetLine());
            if (hzTrig != null) hzTrig.setToolTipText(horizonsTip());
        });
        hzTelnet = new JLabel(horizonsTelnetLine());
        int y = 0;
        for (JComponent c : new JComponent[]{
            new JLabel("Path (catalog lane)"), pathBox,
            new JLabel("VPN provider"), providerBox,
            lockCheck, wanCheck, apply, offBtn, gravityBtn,
            new JLabel("Horizons port"), hzPortBox, hzTelnet, trig
        }) {
            if (c.getClientProperty("gs.pt") == null) face(c, Font.PLAIN, 13);
            if (c instanceof JButton b) skinButton(b, b == apply || b == gravityBtn);
            else if (c instanceof JComboBox<?> box) skinField(box);
            else if (c instanceof JLabel) c.setForeground(MUTED);
            g.gridy = y++;
            g.weightx = 1;
            g.weighty = 0;
            g.fill = GridBagConstraints.HORIZONTAL;
            p.add(c, g);
        }
        JScrollPane sp = new JScrollPane(p);
        sp.setBorder(BorderFactory.createCompoundBorder(
            new EmptyBorder(8, 8, 8, 8),
            BorderFactory.createLineBorder(ACCENT, 1)));
        sp.getViewport().setBackground(PANEL);
        hzTelnet.setForeground(ACCENT);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return sp;
    }

    /** Case form tracks the window width and scrolls vertically when the window is short. */
    static final class FormPanel extends JPanel implements Scrollable {
        FormPanel() { super(new GridBagLayout()); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            int span = orientation == SwingConstants.VERTICAL ? visible.height : visible.width;
            return Math.max(24, span - 24);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    void face(JComponent c, int style, float pt) {
        c.putClientProperty("gs.style", style);
        c.putClientProperty("gs.pt", pt);
        c.setFont(uiFont(style, pt));
    }

    Font uiFont(int style, float pt) {
        float size = Math.max(9f, pt * uiScale);
        return new Font(UI_FAMILY, style, 12).deriveFont(style, size);
    }

    void applyScale() {
        if (frame == null) return;
        int w = frame.getWidth();
        int h = frame.getHeight();
        if (w < 200 || h < 200) return;
        float next = Math.min(w / (float) DESIGN_W, h / (float) DESIGN_H);
        next = Math.max(0.72f, Math.min(next, 2f));
        if (scaleReady && Math.abs(next - uiScale) < 0.015f) return;
        uiScale = next;
        scaleReady = true;
        styleTree(frame.getContentPane());
        int row = Math.max(16, Math.round(22 * uiScale));
        if (catalog != null) catalog.setRowHeight(row);
        if (section9 != null) section9.setRowHeight(row);
        frame.getContentPane().revalidate();
        frame.repaint();
    }

    void styleTree(Component c) {
        if (c instanceof JComponent jc) {
            Object pt = jc.getClientProperty("gs.pt");
            if (pt instanceof Number) {
                Object st = jc.getClientProperty("gs.style");
                int style = st instanceof Number ? ((Number) st).intValue() : Font.PLAIN;
                jc.setFont(uiFont(style, ((Number) pt).floatValue()));
            }
        }
        if (c instanceof Container box) {
            for (Component child : box.getComponents()) styleTree(child);
        }
    }

    void applyPath() {
        String path = String.valueOf(pathBox.getSelectedItem());
        String prov = String.valueOf(providerBox.getSelectedItem());
        if ("vpn".equals(path) && "stacked".equals(probe.provider)) {
            JOptionPane.showMessageDialog(frame,
                "Surfshark is stacked with another tunnel.\nDisconnect one, then Apply.\nAstrill is not a pipeline path.",
                "UNSTACK", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if ("vpn".equals(path) && probe.astrill && !probe.surf) {
            JOptionPane.showMessageDialog(frame,
                "Astrill is up and is not used by the pipeline.\nHold direct on the live nonlineari address.",
                "HKG/direct", JOptionPane.INFORMATION_MESSAGE);
            path = "internet";
            pathBox.setSelectedItem("internet");
            prov = "auto";
        }
        if (isServiceLane(canonLane(path))) {
            armLane(path, true);
            return;
        }
        Map<String, String> kv = new LinkedHashMap<>();
        kv.put("GRAVITY_SWITCHER_ON", armed ? "1" : "0");
        kv.put("GRAVITY_SWITCHER_LOCK", (armed && lockCheck.isSelected()) ? "1" : "0");
        kv.put("GRAVITY_VPN_PROVIDER", "surfshark".equals(prov) ? "surfshark" : "auto");
        kv.put("GRAVITY_OVERLAY", "direct");
        kv.put("GRAVITY_USE_VPN", "0");
        writeEnv(kv);
        writePid();
        appendLog("internet");
        requestRefresh();
    }

    JButton laneButton(String lane, String tip) {
        JButton b = new JButton(lane);
        face(b, Font.BOLD, 12);
        b.setToolTipText(tip);
        skinButton(b, false);
        b.addActionListener(e -> triggerLane(lane));
        return b;
    }

    static String canonLane(String lane) {
        if (lane == null) return "";
        lane = lane.trim().toLowerCase();
        return "firewall".equals(lane) ? "fw" : lane;
    }

    static boolean isServiceLane(String lane) {
        switch (canonLane(lane)) {
            case "vpn":
            case "tor":
            case "i2p":
            case "ssh":
            case "tailscale":
            case "fw":
            case "stunnel":
                return true;
            default:
                return false;
        }
    }

    boolean laneLive(String lane) {
        switch (canonLane(lane)) {
            case "vpn": return probe.surf;
            case "tor": return probe.tor;
            case "i2p": return probe.i2p;
            case "ssh": return probe.ssh;
            case "tailscale": return probe.tailscale;
            case "fw": return probe.firewall;
            case "stunnel": return Probe.tcp("127.0.0.1", horizonsPort());
            default: return false;
        }
    }

    void triggerLane(String lane) {
        if (triggerBusy) return;
        lane = canonLane(lane);
        if (!isServiceLane(lane)) return;
        probe.scan();
        boolean on = !laneLive(lane);
        if (!confirmLane(lane, on)) return;
        dispatchLane(lane, on, false);
    }

    /** Apply path turns the selected lane on. It does not stop the other lanes. */
    void armLane(String lane, boolean on) {
        if (triggerBusy) return;
        lane = canonLane(lane);
        if (!isServiceLane(lane)) return;
        probe.scan();
        if (!confirmLane(lane, on)) return;
        dispatchLane(lane, on, true);
    }

    boolean confirmLane(String lane, boolean on) {
        if ("vpn".equals(lane) && on && "stacked".equals(probe.provider)) {
            JOptionPane.showMessageDialog(frame,
                "Surfshark is stacked with another tunnel.\nDisconnect one, then try again.\nAstrill is not a pipeline path.",
                "UNSTACK", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        if ("vpn".equals(lane) && on && probe.astrill && !probe.surf) {
            JOptionPane.showMessageDialog(frame,
                "Astrill is up and is not used by the pipeline.\nHold direct on the live nonlineari address.",
                "HKG/direct", JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        if ("ssh".equals(lane) && on) {
            String host = envGet("GRAVITY_SSH_HOST").trim();
            if (!sshHostOk(host)) {
                String why = sshHostIsThisMachine(host)
                    ? "Saved host " + host.trim() + " is this computer. A tunnel to it does not leave this network.\n"
                    : "";
                host = JOptionPane.showInputDialog(frame,
                    why + "SSH hop for downloads (user@host).\n"
                        + "Another computer or a VPS. Not this machine, and not a VPN datacenter.\n"
                        + "Install this public key there:\n" + sshPubLine(),
                    "SSH SOCKS tunnel", JOptionPane.QUESTION_MESSAGE);
                if (host == null) return false;
                host = host.trim();
                if (!sshHostOk(host)) {
                    String detail = sshHostIsThisMachine(host)
                        ? "That host is this computer. Use user@host on another machine."
                        : "SSH host must be one token, like user@host.";
                    JOptionPane.showMessageDialog(frame, detail);
                    return false;
                }
            }
            pendingSshHost = host;
        }
        return true;
    }

    static boolean sshHostOk(String host) {
        if (host == null) return false;
        host = host.trim();
        if (host.isEmpty() || host.startsWith("-") || host.length() > 200) return false;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c <= ' ' || c == '"' || c == '\'' || c == '\\') return false;
        }
        return !sshHostIsThisMachine(host);
    }

    /** user@host, or a Host alias. Brackets around an IPv6 address are stripped. */
    static String sshHop(String host) {
        if (host == null) return "";
        String h = host.trim().toLowerCase(Locale.ROOT);
        int at = h.lastIndexOf('@');
        if (at >= 0) h = h.substring(at + 1);
        if (h.startsWith("[") && h.contains("]")) h = h.substring(1, h.indexOf(']'));
        return h;
    }

    static volatile String localName;

    static String localHostName() {
        String cached = localName;
        if (cached != null) return cached;
        String h = "";
        Cmd r = Cmd.run(2, "hostname");
        if (r.code == 0 && r.text != null && !r.text.isBlank()) {
            h = r.text.trim().toLowerCase(Locale.ROOT);
            int nl = h.indexOf('\n');
            if (nl >= 0) h = h.substring(0, nl).trim();
        }
        localName = h;
        return h;
    }

    static boolean sshHostIsThisMachine(String host) {
        String h = sshHop(host);
        if (h.isEmpty()) return false;
        if (h.equals("localhost") || h.equals("localhost.localdomain")
            || h.equals("127.0.0.1") || h.equals("::1") || h.equals("0.0.0.0")) return true;
        String name = localHostName();
        if (name.isEmpty()) return false;
        return h.equals(name) || h.equals(name + ".local");
    }

    static String sshPubLine() {
        File pub = new File(System.getProperty("user.home"), ".ssh/id_ed25519_gravity.pub");
        try {
            if (pub.isFile()) {
                String line = Files.readString(pub.toPath()).trim();
                if (!line.isEmpty()) return line;
            }
        } catch (Exception ignore) {}
        return "~/.ssh/id_ed25519_gravity.pub";
    }

    /**
     * Writes the one-shot trigger. GravityDesktop moves its route controls.
     * Horizons, SSH, and the Surfshark client are started and stopped here.
     * Other lanes run here when Desktop is closed, and in Desktop when that window is open.
     */
    void dispatchLane(String lane, boolean on, boolean fromApply) {
        String seq = String.valueOf(System.currentTimeMillis());
        String host = "ssh".equals(lane) ? pendingSshHost : "";
        Map<String, String> kv = triggerEnv(lane, on, host, seq);
        if (fromApply) {
            kv.put("GRAVITY_SWITCHER_ON", armed ? "1" : "0");
            kv.put("GRAVITY_SWITCHER_LOCK", (armed && lockCheck.isSelected()) ? "1" : "0");
            if (!kv.containsKey("GRAVITY_VPN_PROVIDER")) {
                String prov = String.valueOf(providerBox.getSelectedItem());
                kv.put("GRAVITY_VPN_PROVIDER", "surfshark".equals(prov) ? "surfshark" : "auto");
            }
        }
        boolean desktopUp = procCmdContains("java GravityDesktop");
        // Horizons, the SSH SOCKS process, and the Surfshark client are local.
        // Desktop only moves its route control for those lanes.
        boolean runHere = "stunnel".equals(lane) || "ssh".equals(lane) || "vpn".equals(lane) || !desktopUp;
        kv.put("GRAVITY_TRIGGER_ACTOR", runHere ? "switcher" : "desktop");
        writeEnv(kv);
        writePid();
        appendLog(lane + (on ? "-on" : "-off"));
        if (!desktopUp && !"stunnel".equals(lane)) launchGravityDesktop();
        triggerBusy = true;
        paintTriggers();
        final String laneF = lane;
        final boolean onF = on;
        new Thread(() -> {
            String msg;
            try {
                msg = runHere ? runService(laneF, onF) : (laneLabel(laneF) + (onF ? " → Desktop" : " off → Desktop"));
            } catch (Exception ex) {
                msg = laneF + " " + (ex.getMessage() == null ? "failed" : ex.getMessage());
            }
            final String shown = msg;
            SwingUtilities.invokeLater(() -> {
                triggerBusy = false;
                triggerNote = shown;
                requestRefresh();
            });
        }, "gs-trigger").start();
    }

    static String laneLabel(String lane) {
        switch (lane) {
            case "vpn": return "VPN";
            case "tor": return "Tor";
            case "i2p": return "I2P";
            case "ssh": return "SSH";
            case "tailscale": return "Tailscale";
            case "fw": return "FW";
            case "stunnel": return "Horizons";
            default: return lane;
        }
    }

    Map<String, String> triggerEnv(String lane, boolean on, String sshHost, String seq) {
        Map<String, String> kv = new LinkedHashMap<>();
        kv.put("GRAVITY_TRIGGER", lane);
        kv.put("GRAVITY_TRIGGER_ON", on ? "1" : "0");
        kv.put("GRAVITY_TRIGGER_SEQ", seq);
        String cur = envGet("GRAVITY_OVERLAY").trim().toLowerCase();
        switch (lane) {
            case "vpn":
                if (on) {
                    kv.put("GRAVITY_USE_VPN", "1");
                    kv.put("GRAVITY_VPN_PROVIDER", "surfshark");
                    kv.put("GRAVITY_OVERLAY", "direct");
                } else {
                    kv.put("GRAVITY_USE_VPN", "0");
                    kv.put("GRAVITY_VPN_PROVIDER", "auto");
                }
                break;
            case "tor":
                kv.put("GRAVITY_TOR", on ? "1" : "0");
                kv.put("GRAVITY_USE_VPN", "0");
                if (on) kv.put("GRAVITY_OVERLAY", "tor");
                else if ("tor".equals(cur)) kv.put("GRAVITY_OVERLAY", "direct");
                break;
            case "i2p":
                kv.put("GRAVITY_I2P", on ? "1" : "0");
                kv.put("GRAVITY_USE_VPN", "0");
                if (on) kv.put("GRAVITY_OVERLAY", "i2p");
                else if ("i2p".equals(cur)) kv.put("GRAVITY_OVERLAY", "direct");
                break;
            case "ssh":
                kv.put("GRAVITY_SSH", on ? "1" : "0");
                kv.put("GRAVITY_USE_VPN", "0");
                if (on) {
                    kv.put("GRAVITY_OVERLAY", "ssh");
                    if (sshHost != null && sshHostOk(sshHost)) kv.put("GRAVITY_SSH_HOST", sshHost.trim());
                } else if ("ssh".equals(cur)) kv.put("GRAVITY_OVERLAY", "direct");
                break;
            case "tailscale":
                kv.put("GRAVITY_TAILSCALE", on ? "1" : "0");
                kv.put("GRAVITY_USE_VPN", "0");
                if (on) kv.put("GRAVITY_OVERLAY", "tailscale");
                else if ("tailscale".equals(cur)) kv.put("GRAVITY_OVERLAY", "direct");
                break;
            case "fw":
                kv.put("GRAVITY_FW", on ? "1" : "0");
                break;
            case "stunnel":
                kv.put("GRAVITY_STUNNEL", on ? "1" : "0");
                kv.put("GRAVITY_HORIZONS_PORT", String.valueOf(horizonsPort()));
                break;
            default:
                break;
        }
        return kv;
    }

    String runService(String lane, boolean on) {
        switch (lane) {
            case "vpn": return serviceVpn(on);
            case "tor": return serviceTor(on);
            case "i2p": return serviceI2p(on);
            case "ssh": return serviceSsh(on);
            case "tailscale": return serviceTailscale(on);
            case "fw": return serviceFw(on);
            case "stunnel": return serviceStunnel(on);
            default: return "";
        }
    }

    static final String SURFSHARK_BIN = "/usr/bin/surfshark";

    String serviceVpn(boolean on) {
        if (surfsharkClientInstalled() || surfsharkSock().isFile() || surfsharkSock().exists()) {
            return serviceSurfsharkClient(on);
        }
        String profile = surfsharkProfile(false);
        if (on) {
            if (profile == null) return "Surfshark is not connected";
            if (surfsharkProfile(true) != null) return "Surfshark up";
            return nmcliVerb("up", profile, "Surfshark up");
        }
        String active = surfsharkProfile(true);
        if (active == null) return "Surfshark down";
        return nmcliVerb("down", active, "Surfshark down");
    }

    /** Official Surfshark app. The daemon socket is the connect/disconnect path. The saved OpenVPN profile is not. */
    String serviceSurfsharkClient(boolean on) {
        if (on) {
            if (surfsharkIfaceUp()) return "Surfshark up";
            ensureSurfsharkClient();
            String ipc = surfsharkIpc("connect", "wg");
            if (ipcOk(ipc)) {
                for (int i = 0; i < 20; i++) {
                    if (surfsharkIfaceUp()) return "Surfshark up";
                    try { Thread.sleep(300); } catch (InterruptedException ignore) {}
                }
                return "Surfshark connecting";
            }
            if (ipc != null && ipc.contains("Add the wg connection first")) {
                return "Surfshark window is open. Connect there. Switcher then turns that tunnel off.";
            }
            String msg = ipcMessage(ipc);
            return msg.isEmpty() ? "Surfshark client open" : msg;
        }
        surfsharkIpc("disconnect", "wg");
        surfsharkIpc("removeConnection", "wg");
        surfsharkIpc("removeIPV6Connection", "wg");
        if (surfsharkIfaceUp()) {
            String active = surfsharkProfile(true);
            if (active != null) return nmcliVerb("down", active, "Surfshark down");
        }
        return "Surfshark down";
    }

    static boolean surfsharkClientInstalled() {
        return new File(SURFSHARK_BIN).isFile();
    }

    static File surfsharkSock() {
        String rt = System.getenv("XDG_RUNTIME_DIR");
        if (rt == null || rt.isBlank()) rt = "/run/user/1000";
        return new File(rt, "surfsharkd.sock");
    }

    static boolean surfsharkIfaceUp() {
        Cmd r = Cmd.run(3, "ip", "-o", "link", "show");
        for (String line : r.text.split("\\R")) {
            String l = line.toLowerCase();
            if (!l.contains("surfshark")) continue;
            if (l.contains("no-carrier") || l.contains("state down")) continue;
            if (l.contains("lower_up") || l.contains(",up,")) return true;
        }
        return false;
    }

    static void ensureSurfsharkClient() {
        if (procCmdContains("/opt/Surfshark/surfshark")) {
            for (int i = 0; i < 20 && !surfsharkSock().exists(); i++) {
                try { Thread.sleep(250); } catch (InterruptedException ignore) {}
            }
            return;
        }
        try {
            new ProcessBuilder(SURFSHARK_BIN)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        } catch (Exception ignore) {}
        for (int i = 0; i < 24 && !surfsharkSock().exists(); i++) {
            try { Thread.sleep(250); } catch (InterruptedException ignore) {}
        }
    }

    /** One JSON line to surfsharkd. service is "wg" or "openvpn". Null when the socket is absent. */
    static String surfsharkIpc(String method, String service) {
        File sock = surfsharkSock();
        if (!sock.exists()) return null;
        String payload = "{\"method\":\"" + method + "\",\"params\":[\"" + service + "\"]}\n";
        try (SocketChannel ch = SocketChannel.open(UnixDomainSocketAddress.of(sock.toPath()))) {
            ch.socket().setSoTimeout(4000);
            ByteBuffer out = ByteBuffer.wrap(payload.getBytes(StandardCharsets.UTF_8));
            while (out.hasRemaining()) ch.write(out);
            InputStream in = ch.socket().getInputStream();
            byte[] buf = new byte[4096];
            StringBuilder sb = new StringBuilder();
            while (true) {
                int n = in.read(buf);
                if (n < 0) break;
                sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                if (sb.indexOf("\n") >= 0) break;
            }
            return sb.toString().trim();
        } catch (Exception ex) {
            return ex.getMessage() == null ? "surfshark ipc failed" : ex.getMessage();
        }
    }

    static boolean ipcOk(String raw) {
        return raw != null && raw.contains("\"type\":\"result\"");
    }

    static String ipcMessage(String raw) {
        if (raw == null || raw.isBlank()) return "";
        int key = raw.indexOf("\"message\":");
        if (key < 0) return Cmd.scrub(raw);
        int q1 = raw.indexOf('"', key + 10);
        int q2 = q1 < 0 ? -1 : raw.indexOf('"', q1 + 1);
        if (q1 < 0 || q2 < 0) return Cmd.scrub(raw);
        return raw.substring(q1 + 1, q2);
    }

    static String nmcliVerb(String verb, String profile, String ok) {
        Cmd r = Cmd.run(45, "nmcli", "connection", verb, profile);
        if (r.code == 0) return ok;
        String t = Cmd.scrub(r.text);
        return t.isEmpty() ? ("nmcli exit " + r.code) : t;
    }

    /** A NetworkManager profile whose name contains surfshark. Never tailscale0. */
    static String surfsharkProfile(boolean activeOnly) {
        Cmd r = activeOnly
            ? Cmd.run(8, "nmcli", "-t", "-f", "NAME", "connection", "show", "--active")
            : Cmd.run(8, "nmcli", "-t", "-f", "NAME", "connection", "show");
        for (String line : r.text.split("\\R")) {
            String name = line.trim();
            if (name.toLowerCase().contains("surfshark")) return name;
        }
        return null;
    }

    String serviceTor(boolean on) {
        boolean port = Probe.tcp("127.0.0.1", 9050);
        if (on) {
            if (port) return "Tor :9050";
            String err = systemctl("start", "tor");
            return err.isEmpty() ? "Tor starting" : err;
        }
        if (!port && !unitActive("tor")) return "Tor off";
        String err = systemctl("stop", "tor");
        return err.isEmpty() ? "Tor off" : err;
    }

    String serviceI2p(boolean on) {
        boolean live = Probe.tcp("127.0.0.1", 4444) || Probe.tcp("127.0.0.1", 4447);
        if (!on) {
            if (!live && !unitActive("i2pd") && !unitActive("i2p")) return "I2P off";
            String err = "";
            if (unitActive("i2pd")) err = systemctl("stop", "i2pd");
            if (err.isEmpty() && unitActive("i2p")) err = systemctl("stop", "i2p");
            return err.isEmpty() ? "I2P off" : err;
        }
        if (live) return "I2P up";
        if (!i2pInstalled()) return "I2P is not installed";
        String err = systemctl("start", "i2pd");
        if (err.toLowerCase().contains("not found")) return "I2P is not installed";
        return err.isEmpty() ? "I2P starting" : err;
    }

    static boolean i2pInstalled() {
        if (new File("/usr/bin/i2pd").isFile() || new File("/usr/bin/i2prouter").isFile()
            || new File("/usr/bin/i2p").isFile() || new File("/usr/local/bin/i2pd").isFile()) return true;
        return commandOnPath("i2pd") || commandOnPath("i2prouter") || commandOnPath("i2p");
    }

    String serviceSsh(boolean on) {
        if (on) return startSshSocks();
        stopSshSocks();
        rememberSshProxy(false);
        return Probe.tcp("127.0.0.1", 1080) ? "SSH SOCKS still on :1080" : "SSH SOCKS off";
    }

    String startSshSocks() {
        if (Probe.tcp("127.0.0.1", 1080)) {
            rememberSshProxy(true);
            return "SSH SOCKS already on :1080";
        }
        String host = pendingSshHost == null || pendingSshHost.isBlank() ? envGet("GRAVITY_SSH_HOST").trim() : pendingSshHost.trim();
        if (!sshHostOk(host)) return "SSH host missing — need user@host on another computer";
        File key = new File(System.getProperty("user.home"), ".ssh/id_ed25519_gravity");
        if (!key.isFile()) {
            key.getParentFile().mkdirs();
            Cmd.run(20, "ssh-keygen", "-t", "ed25519", "-f", key.getAbsolutePath(), "-N", "", "-C", "gravity-socks");
        }
        try {
            SSH_LOG.getParentFile().mkdirs();
            Files.writeString(SSH_LOG.toPath(), "", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            ProcessBuilder pb = new ProcessBuilder("ssh", "-N", "-D", "127.0.0.1:1080",
                "-i", key.getAbsolutePath(),
                "-o", "IdentitiesOnly=yes",
                "-o", "ExitOnForwardFailure=yes",
                "-o", "ServerAliveInterval=30",
                "-o", "ServerAliveCountMax=3",
                "-o", "BatchMode=yes",
                "-o", "ConnectTimeout=8",
                "-o", "StrictHostKeyChecking=accept-new",
                host);
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(SSH_LOG));
            sshSocksProc = pb.start();
            for (int i = 0; i < 40; i++) {
                if (Probe.tcp("127.0.0.1", 1080)) {
                    rememberSshProxy(true);
                    return "SSH SOCKS up :1080 → " + host;
                }
                Process running = sshSocksProc;
                if (running == null || !running.isAlive()) break;
                Thread.sleep(250);
            }
            String err = sshFailure(host);
            stopSshSocks();
            rememberSshProxy(false);
            return err;
        } catch (Exception ex) {
            return "ssh " + (ex.getMessage() == null ? "failed" : ex.getMessage());
        }
    }

    static String sshFailure(String host) {
        String tail = sshLogTail();
        String low = tail.toLowerCase(Locale.ROOT);
        if (low.contains("permission denied") || low.contains("publickey")) {
            return "SSH refused the key — install the public key on " + host;
        }
        if (low.contains("connection refused")) return "SSH port closed on " + host;
        if (low.contains("could not resolve") || low.contains("name or service not known")) {
            return "SSH host did not resolve: " + host;
        }
        if (low.contains("host key verification")) return "SSH host key changed for " + host;
        if (!tail.isEmpty()) return tail;
        return "SSH SOCKS failed — install the public key on " + host;
    }

    static String sshLogTail() {
        try {
            if (!SSH_LOG.isFile()) return "";
            String text = Files.readString(SSH_LOG.toPath());
            String last = "";
            for (String line : text.split("\\R")) {
                String t = line.trim();
                if (t.isEmpty()) continue;
                if (t.toLowerCase(Locale.ROOT).startsWith("warning: permanently added")) continue;
                last = t;
            }
            return last.length() > 160 ? last.substring(last.length() - 160) : last;
        } catch (Exception ignore) {
            return "";
        }
    }

    /** Publish the SOCKS URL while the tunnel is up, and drop it when this tunnel stops. */
    static void rememberSshProxy(boolean on) {
        Map<String, String> kv = new LinkedHashMap<>();
        if (on) {
            kv.put("GRAVITY_PROXY", SSH_PROXY);
            kv.put("GRAVITY_GEO_PROXY", SSH_PROXY);
        } else {
            if (SSH_PROXY.equals(envGet("GRAVITY_PROXY").trim())) kv.put("GRAVITY_PROXY", "");
            if (SSH_PROXY.equals(envGet("GRAVITY_GEO_PROXY").trim())) kv.put("GRAVITY_GEO_PROXY", "");
        }
        if (!kv.isEmpty()) writeEnv(kv);
    }

    void stopSshSocks() {
        Process p = sshSocksProc;
        sshSocksProc = null;
        if (p != null) p.destroy();
        sigtermSocksSsh();
    }

    String serviceTailscale(boolean on) {
        boolean live = tailscaleUp();
        if (on == live) return live ? "Tailscale up" : "Tailscale down";
        Cmd r = Cmd.run(45, "tailscale", on ? "up" : "down");
        if (r.code == 0) return on ? "Tailscale up" : "Tailscale down";
        String t = Cmd.scrub(r.text);
        return "tailscale exit " + r.code + (t.isEmpty() ? "" : " " + t);
    }

    static boolean tailscaleUp() {
        Cmd r = Cmd.run(4, "ip", "-4", "-o", "addr", "show", "dev", "tailscale0");
        return r.code == 0 && r.text.contains("inet ");
    }

    String serviceFw(boolean on) {
        String unit = firewallUnit();
        boolean live = unitActive(unit);
        if (on) {
            if (live) return unit + " on";
            String err = systemctl("start", unit);
            return err.isEmpty() ? unit + " on" : err;
        }
        if (!live) return unit + " off";
        String err = systemctl("stop", unit);
        return err.isEmpty() ? unit + " off" : err;
    }

    static String firewallUnit() {
        for (String unit : new String[]{"ufw", "firewalld", "nftables"}) {
            if (unitActive(unit)) return unit;
        }
        return "ufw";
    }

    static boolean unitActive(String unit) {
        Cmd r = Cmd.run(8, "systemctl", "is-active", unit);
        return r.code == 0 && r.text.startsWith("active");
    }

    static String systemctl(String verb, String unit) {
        Cmd r = Cmd.run(45, "systemctl", verb, unit);
        if (r.code == 0) return "";
        String t = Cmd.scrub(r.text);
        return t.isEmpty() ? ("systemctl " + verb + " " + unit + " exit " + r.code) : t;
    }

    static boolean commandOnPath(String name) {
        Cmd r = Cmd.run(3, "sh", "-c", "command -v " + name);
        return r.code == 0 && !r.text.isEmpty();
    }

    static void sigtermSocksSsh() {
        long me = selfUid();
        File[] pids = new File("/proc").listFiles(f -> f.getName().chars().allMatch(Character::isDigit));
        if (pids == null) return;
        for (File pid : pids) {
            try {
                String cmd = Files.readString(new File(pid, "cmdline").toPath()).replace('\0', ' ');
                if (!cmd.contains("ssh") || !cmd.contains("127.0.0.1:1080")) continue;
                if (me >= 0) {
                    Object u = Files.getAttribute(pid.toPath(), "unix:uid");
                    long uid = u instanceof Integer ? ((Integer) u).longValue() : u instanceof Long ? (Long) u : -2;
                    if (uid != me) continue;
                }
                Cmd.run(2, "kill", "-TERM", pid.getName());
            } catch (Exception ignore) {}
        }
    }

    static long selfUid() {
        try {
            Object u = Files.getAttribute(Path.of("/proc/self"), "unix:uid");
            if (u instanceof Integer) return ((Integer) u).longValue();
            if (u instanceof Long) return (Long) u;
        } catch (Exception ignore) {}
        return -1;
    }

    int horizonsPort() {
        return hzPortBox != null && "6770".equals(String.valueOf(hzPortBox.getSelectedItem())) ? 6770 : 6775;
    }

    String horizonsTelnetLine() {
        return "telnet localhost " + horizonsPort() + "    TLS → ssd.jpl.nasa.gov:6770";
    }

    String horizonsTip() {
        return "ON attaches Documents/horizons_stunnel_client.conf and starts stunnel. "
            + "6775 is the port in that JPL file. 6770 changes only the local accept line. "
            + "TLS still connects to ssd.jpl.nasa.gov:6770. Choosing a port does not start stunnel.";
    }

    /** Copy the JPL client file into ~/.config/stunnel and return that installed path. */
    Path attachJplConf() throws IOException {
        STUNNEL_CONF.getParentFile().mkdirs();
        if (JPL_STUNNEL_CONF.isFile()) {
            Files.copy(JPL_STUNNEL_CONF.toPath(), JPL_STUNNEL_INSTALLED.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        if (!JPL_STUNNEL_INSTALLED.isFile()) {
            throw new IOException("JPL config missing: " + JPL_STUNNEL_CONF.getAbsolutePath());
        }
        return JPL_STUNNEL_INSTALLED.toPath();
    }

    /**
     * JPL ships {@code accept = 127.0.0.1:6775}. Their instructions allow changing
     * that local port. Nothing else in the attached file is rewritten.
     */
    static String applyLocalAccept(String jpl, int port) {
        Matcher m = Pattern.compile("(?m)^(\\s*accept\\s*=\\s*)127\\.0\\.0\\.1:\\d+\\s*$").matcher(jpl);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + "127.0.0.1:" + port));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    void writeHorizonsConf(int port) throws IOException {
        String jpl = Files.readString(attachJplConf());
        String home = System.getProperty("user.home");
        String text = """
            ; Gravity Switcher runtime wrapper.
            ; Service definition is the attached NASA JPL file:
            ; %s
            ; Copied from %s
            foreground = yes
            pid = %s/.config/stunnel/horizons.pid
            output = %s/.config/stunnel/horizons.log
            debug = notice

            %s
            """.formatted(
                JPL_STUNNEL_INSTALLED.getAbsolutePath(),
                JPL_STUNNEL_CONF.getAbsolutePath(),
                home, home,
                applyLocalAccept(jpl, port).stripTrailing());
        if (!text.endsWith("\n")) text = text + "\n";
        Files.writeString(STUNNEL_CONF.toPath(), text);
    }

    String serviceStunnel(boolean on) {
        int port = horizonsPort();
        boolean live = Probe.tcp("127.0.0.1", port);
        if (on) {
            if (live) return "telnet localhost " + port;
            if (!new File("/usr/bin/stunnel").isFile()) return "stunnel is not installed";
            try {
                writeHorizonsConf(port);
                stopHorizonsStunnel();
                ProcessBuilder pb = new ProcessBuilder("/usr/bin/stunnel", STUNNEL_CONF.getAbsolutePath());
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(STUNNEL_CONF.getParentFile(), "horizons.err")));
                stunnelProc = pb.start();
                Thread.sleep(700);
                return Probe.tcp("127.0.0.1", port)
                    ? "telnet localhost " + port
                    : "stunnel did not bind :" + port;
            } catch (Exception ex) {
                return "stunnel " + (ex.getMessage() == null ? "failed" : ex.getMessage());
            }
        }
        stopHorizonsStunnel();
        return Probe.tcp("127.0.0.1", port) ? "Horizons stunnel still on :" + port : "Horizons stunnel off";
    }

    void stopHorizonsStunnel() {
        Process p = stunnelProc;
        stunnelProc = null;
        if (p != null) p.destroy();
        long me = selfUid();
        File[] pids = new File("/proc").listFiles(f -> f.getName().chars().allMatch(Character::isDigit));
        if (pids == null) return;
        for (File pid : pids) {
            try {
                String cmd = Files.readString(new File(pid, "cmdline").toPath()).replace('\0', ' ');
                if (!cmd.contains("stunnel") || !cmd.contains("gravity-horizons.conf")) continue;
                if (me >= 0) {
                    Object u = Files.getAttribute(pid.toPath(), "unix:uid");
                    long uid = u instanceof Integer ? ((Integer) u).longValue() : u instanceof Long ? (Long) u : -2;
                    if (uid != me) continue;
                }
                Cmd.run(2, "kill", "-TERM", pid.getName());
            } catch (Exception ignore) {}
        }
    }

    void paintTriggers() {
        paintTrigger(vpnTrig, "VPN", probe.surf);
        paintTrigger(torTrig, "Tor", probe.tor);
        paintTrigger(i2pTrig, "I2P", probe.i2p);
        paintTrigger(sshTrig, "SSH", probe.ssh);
        paintTrigger(tsTrig, "Tailscale", probe.tailscale);
        paintTrigger(fwTrig, "FW", probe.firewall);
        paintTrigger(hzTrig, "Horizons", probe.horizons);
    }

    void paintTrigger(JButton b, String name, boolean live) {
        if (b == null) return;
        b.setText(name + (live ? " ON" : " off"));
        b.setEnabled(!triggerBusy);
        skinButton(b, live);
    }

    static final class Cmd {
        final int code;
        final String text;
        Cmd(int code, String text) { this.code = code; this.text = text; }
        static Cmd run(long seconds, String... args) {
            try {
                Process p = new ProcessBuilder(args).redirectErrorStream(true).start();
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                Thread drain = new Thread(() -> {
                    try (InputStream in = p.getInputStream()) { in.transferTo(buf); }
                    catch (Exception ignore) {}
                }, "gs-cmd");
                drain.setDaemon(true);
                drain.start();
                boolean done = p.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS);
                if (!done) {
                    p.destroyForcibly();
                    return new Cmd(124, "timed out");
                }
                try { drain.join(800); } catch (InterruptedException ignore) {}
                String s = buf.toString(StandardCharsets.UTF_8).trim();
                if (s.length() > 8000) s = s.substring(s.length() - 8000);
                return new Cmd(p.exitValue(), s);
            } catch (Exception ex) {
                return new Cmd(1, ex.getMessage() == null ? "failed" : ex.getMessage());
            }
        }
        static String scrub(String s) {
            if (s == null || s.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (String line : s.split("\\R")) {
                String l = line.toLowerCase();
                if (l.contains("node key") || l.contains("nodekey") || l.contains("machine key") || l.contains("auth key")) continue;
                if (sb.length() > 0) sb.append(' ');
                sb.append(line.trim());
            }
            String t = sb.toString().trim();
            return t.length() > 160 ? t.substring(t.length() - 160) : t;
        }
    }

    void toggleArmed() { setArmed(!armed); }

    void setArmed(boolean on) {
        armed = on;
        if (lockCheck != null) lockCheck.setSelected(on);
        paintOnOff();
        if (on) {
            applyPath();
        } else {
            restoreNormal(true);
            requestRefresh();
        }
    }

    void paintOnOff() {
        if (onOffBtn == null) return;
        if (armed) {
            onOffBtn.setText("ON");
            skinButton(onOffBtn, true);
        } else {
            onOffBtn.setText("OFF");
            skinButton(onOffBtn, false);
        }
    }

    void skinButton(AbstractButton b, boolean primary) {
        String skin = primary ? "on" : "off";
        if (skin.equals(b.getClientProperty("gs.skin"))) return;
        b.putClientProperty("gs.skin", skin);
        b.setOpaque(true);
        b.setContentAreaFilled(true);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(primary ? ACCENT : LINE, 1),
            new EmptyBorder(6, 12, 6, 12)));
        b.setBackground(primary ? ACCENT : BTN);
        b.setForeground(primary ? BG : TEXT);
    }

    void skinField(JComponent c) {
        c.setBackground(FIELD);
        c.setForeground(TEXT);
        c.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        c.setOpaque(true);
    }

    void skinTable(JTable t) {
        t.setBackground(FIELD);
        t.setForeground(TEXT);
        t.setGridColor(LINE);
        t.setSelectionBackground(ACCENT);
        t.setSelectionForeground(BG);
        t.setOpaque(true);
        if (t.getTableHeader() != null) {
            t.getTableHeader().setBackground(PANEL);
            t.getTableHeader().setForeground(MUTED);
            t.getTableHeader().setOpaque(true);
        }
    }

    void writePid() {
        try {
            PID.getParentFile().mkdirs();
            Files.writeString(PID.toPath(), String.valueOf(ProcessHandle.current().pid()),
                StandardCharsets.UTF_8);
            Set<PosixFilePermission> mode = EnumSet.of(
                PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(PID.toPath(), mode);
        } catch (Exception ignore) {}
    }

    static String envGet(String key) {
        if (!ENV.isFile()) return "";
        try (BufferedReader br = new BufferedReader(new FileReader(ENV))) {
            String ln;
            String prefix = key + "=";
            while ((ln = br.readLine()) != null) {
                if (ln.trim().startsWith(prefix)) return ln.substring(prefix.length()).trim();
            }
        } catch (Exception ignore) {}
        return "";
    }

    void restoreNormal(boolean log) {
        boolean was = armed || "1".equals(envGet("GRAVITY_SWITCHER_LOCK"));
        if (!was) {
            try { Files.deleteIfExists(PID.toPath()); } catch (Exception ignore) {}
            armed = false;
            paintOnOff();
            return;
        }
        Map<String, String> kv = new LinkedHashMap<>();
        kv.put("GRAVITY_SWITCHER_ON", "0");
        kv.put("GRAVITY_SWITCHER_LOCK", "0");
        kv.put("GRAVITY_OVERLAY", "direct");
        kv.put("GRAVITY_USE_VPN", "0");
        kv.put("GRAVITY_VPN_PROVIDER", "auto");
        writeEnv(kv);
        try { Files.deleteIfExists(PID.toPath()); } catch (Exception ignore) {}
        if (log) appendLog("internet");
        armed = false;
        paintOnOff();
    }

    void shutdownNormal() {
        restoreNormal(true);
        if (frame != null) frame.dispose();
        System.exit(0);
    }

    void tryStart(String bin) {
        try { new ProcessBuilder(bin).redirectErrorStream(true).start(); } catch (Exception ignore) {}
    }

    JComponent antiAgencyPane() {
        JPanel p = new FormPanel();
        p.setBackground(PANEL);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 8, 4, 8);
        g.anchor = GridBagConstraints.WEST;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        antiStatus = new JLabel("  agent of change — not assigned");
        antiStatus.setForeground(MUTED);
        JButton apiOn = new JButton("API ON");
        apiOn.setToolTipText("Starts gravity-anti-agency serve on 127.0.0.1:" + ANTI_PORT + ". Closing this applet leaves that API up.");
        apiOn.addActionListener(e -> startAntiAgency());
        JButton attend = new JButton("Attend");
        attend.setToolTipText("Reads the gravity audio jobs through the anti-agency API.");
        attend.addActionListener(e -> antiCall("GET", "/api/attend", null));
        JTextField screen = new JTextField();
        screen.setToolTipText("Text to screen. A suppressed payload is not sent to the pipeline.");
        JButton screenBtn = new JButton("Screen");
        screenBtn.addActionListener(e -> antiCall(
            "POST", "/api/screen", "{\"text\":\"" + jsonEsc(screen.getText()) + "\"}"));
        JTextField path = new JTextField();
        path.setToolTipText("Local audio file: mp3, wav, aac, aif, aiff, flac, m4a.");
        JComboBox<String> norm = new JComboBox<>(new String[]{"off", "peak", "loudness"});
        JButton submit = new JButton("Submit");
        submit.setToolTipText("Queues that file as a gravity audio master. Requires the gravity-desktop agreement.");
        submit.addActionListener(e -> antiCall(
            "POST",
            "/api/submit",
            "{\"path\":\"" + jsonEsc(path.getText().trim()) + "\",\"norm\":\"" + jsonEsc(String.valueOf(norm.getSelectedItem())) + "\"}"));
        antiReport = area("Agent of change\nNot on the hop. Attend only reads.\nScreen suppresses reassignment and an automaton agent using xAI Grok with an injected vocabulary.\nSubmit waits while a download or pipeline job is running.\n");
        antiReport.setRows(12);
        int y = 0;
        for (JComponent c : new JComponent[]{
            antiStatus, apiOn, attend,
            new JLabel("Screen text"), screen, screenBtn,
            new JLabel("Audio file"), path, norm, submit
        }) {
            if (c.getClientProperty("gs.pt") == null) face(c, Font.PLAIN, 13);
            if (c instanceof JButton b) skinButton(b, b == apiOn || b == attend);
            else if (c instanceof JComboBox<?> || c instanceof JTextField) skinField(c);
            else if (c instanceof JLabel && c != antiStatus) c.setForeground(MUTED);
            g.gridy = y++;
            g.weighty = 0;
            p.add(c, g);
        }
        JPanel hold = new JPanel(new BorderLayout());
        hold.setBackground(BG);
        hold.setBorder(new EmptyBorder(8, 8, 8, 8));
        JScrollPane form = new JScrollPane(p);
        form.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        form.getViewport().setBackground(PANEL);
        form.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollPane report = new JScrollPane(antiReport);
        report.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        report.getViewport().setBackground(FIELD);
        hold.add(form, BorderLayout.NORTH);
        hold.add(report, BorderLayout.CENTER);
        return hold;
    }

    JComponent apr12Pane() {
        JPanel p = new FormPanel();
        p.setBackground(PANEL);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 8, 4, 8);
        g.anchor = GridBagConstraints.WEST;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        JLabel title = new JLabel("APR12");
        title.setForeground(ACCENT);
        face(title, Font.BOLD, 16);
        JLabel note = new JLabel("Picture and NLSC sibling, started together.");
        note.setForeground(MUTED);
        apr12Path = new JTextField("");
        apr12Path.setToolTipText("A .gif with name.nls, a video, or an .nls soundtrack. A gravity mix.nls plays with the mp4 beside that folder.");
        apr12Trig = new JButton("Trigger");
        apr12Trig.setToolTipText("Exec APR12. A second click stops it.");
        apr12Trig.addActionListener(e -> triggerApr12());
        apr12Log = area("");
        apr12Log.setRows(8);
        int y = 0;
        for (JComponent c : new JComponent[]{title, note, apr12Path, apr12Trig}) {
            if (c != title && c.getClientProperty("gs.pt") == null) face(c, Font.PLAIN, 13);
            if (c instanceof JButton b) skinButton(b, false);
            else if (c instanceof JTextField) skinField(c);
            g.gridy = y++;
            g.weighty = 0;
            p.add(c, g);
        }
        JPanel hold = new JPanel(new BorderLayout());
        hold.setBackground(BG);
        hold.setBorder(new EmptyBorder(8, 8, 8, 8));
        JScrollPane form = new JScrollPane(p);
        form.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        form.getViewport().setBackground(PANEL);
        form.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollPane report = new JScrollPane(apr12Log);
        report.setBorder(BorderFactory.createLineBorder(ACCENT, 1));
        report.getViewport().setBackground(FIELD);
        hold.add(form, BorderLayout.NORTH);
        hold.add(report, BorderLayout.CENTER);
        return hold;
    }

    void triggerApr12() {
        Process live = apr12Proc;
        if (live != null && live.isAlive()) {
            live.destroy();
            if (apr12Log != null) apr12Log.append("stop\n");
            return;
        }
        String path = apr12Path == null ? "" : apr12Path.getText().trim();
        if (path.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Give a .gif, a video, or an .nls path.");
            return;
        }
        File home = new File(System.getProperty("user.home"));
        File here = new File(System.getProperty("user.dir"));
        File script = firstExisting(
            new File(here, "../Gravity-NLS/apr12/apr12_play.py"),
            new File(home, "Gravity-v2.0/Gravity-NLS/apr12/apr12_play.py"),
            new File(home, "Gravity-v1.2.1/Gravity-NLS/apr12/apr12_play.py"),
            new File(home, "Projects/Gravity-NLS/apr12/apr12_play.py"));
        if (script == null) {
            JOptionPane.showMessageDialog(frame,
                "apr12_play.py was not found beside this program or under ~/Projects/Gravity-NLS/apr12.",
                "APR12", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            ProcessBuilder pb = new ProcessBuilder(
                "python3", script.getAbsolutePath(), path);
            pb.directory(script.getParentFile());
            String display = System.getenv("DISPLAY");
            pb.environment().put("DISPLAY", display == null || display.isBlank() ? ":0" : display);
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            apr12Proc = proc;
            if (apr12Trig != null) {
                apr12Trig.setText("Stop");
                skinButton(apr12Trig, true);
            }
            if (apr12Log != null) apr12Log.setText("");
            new Thread(() -> {
                try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        String shown = line;
                        SwingUtilities.invokeLater(() -> {
                            if (apr12Log != null) apr12Log.append(shown + "\n");
                        });
                    }
                } catch (Exception ignore) {}
                int status;
                try { status = proc.waitFor(); } catch (InterruptedException ex) { status = -1; }
                final int code = status;
                SwingUtilities.invokeLater(() -> {
                    if (apr12Proc == proc) apr12Proc = null;
                    if (apr12Trig != null) {
                        apr12Trig.setText("Trigger");
                        skinButton(apr12Trig, false);
                    }
                    if (apr12Log != null) apr12Log.append("exit " + code + "\n");
                });
            }, "apr12").start();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(frame, "APR12 failed: " + ex.getMessage());
        }
    }

    void startAntiAgency() {
        if (Probe.tcp("127.0.0.1", ANTI_PORT)) {
            if (antiReport != null) antiReport.setText("API already on 127.0.0.1:" + ANTI_PORT + "\n");
            return;
        }
        File home = new File(System.getProperty("user.home"));
        File log = new File(home, ".local/share/gravity-anti-agency-api.log");
        if (log.getParentFile() != null) log.getParentFile().mkdirs();
        File bin = firstExisting(
            new File(home, "Projects/gravity-anti-agency/target/release/gravity-anti-agency"),
            new File(home, "Projects/gravity-anti-agency/target/debug/gravity-anti-agency"));
        File rest = new File(home, "Projects/gravity-anti-agency/python/rest.py");
        if (bin == null || !rest.isFile()) {
            JOptionPane.showMessageDialog(frame,
                "gravity-anti-agency binary or python/rest.py was not found under ~/Projects/gravity-anti-agency.",
                "anti-agency", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(), "serve");
            pb.directory(bin.getParentFile());
            pb.environment().put("GRAVITY_ANTI_AGENCY_REST", rest.getAbsolutePath());
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(ProcessBuilder.Redirect.appendTo(log));
            pb.start();
            if (antiReport != null) antiReport.setText("Starting API on 127.0.0.1:" + ANTI_PORT + "\n");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(frame, "anti-agency API failed: " + ex.getMessage());
        }
    }

    void antiCall(String method, String path, String body) {
        if (antiReport != null) antiReport.setText(method + " " + path + "\n");
        new Thread(() -> {
            String raw = antiHttp(method, path, body);
            String shown = antiPresent(raw);
            SwingUtilities.invokeLater(() -> {
                if (antiReport != null) antiReport.setText(shown);
            });
        }, "anti-agency").start();
    }

    static String antiHttp(String method, String path, String body) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL("http://127.0.0.1:" + ANTI_PORT + path).openConnection();
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(20000);
            conn.setRequestMethod(method);
            conn.setRequestProperty("Accept", "application/json");
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (in == null) return "{\"ok\":false,\"error\":\"HTTP " + code + "\"}";
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return "{\"ok\":false,\"error\":\"" + jsonEsc(msg) + "\"}";
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static String antiPresent(String raw) {
        if (raw == null || raw.isBlank()) return "empty response\n";
        String error = jsonStringField(raw, "error");
        String report = jsonStringField(raw, "report");
        if (!error.isEmpty()) return error + "\n";
        if (!report.isEmpty()) return report + "\n";
        return raw;
    }

    static String jsonStringField(String json, String key) {
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        if (i < 0) return "";
        int colon = json.indexOf(':', i + needle.length());
        if (colon < 0) return "";
        int q = json.indexOf('"', colon + 1);
        if (q < 0) return "";
        StringBuilder out = new StringBuilder();
        for (int p = q + 1; p < json.length(); p++) {
            char c = json.charAt(p);
            if (c == '\\' && p + 1 < json.length()) {
                char n = json.charAt(++p);
                if (n == 'n') out.append('\n');
                else if (n == 'r') out.append('\r');
                else out.append(n);
                continue;
            }
            if (c == '"') break;
            out.append(c);
        }
        return out.toString();
    }

    static String jsonEsc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r");
    }

    /** Switcher writes the want-flag. GravityDesktop sees it and starts gravity-serve, which binds :4242. */
    void requestGravityServer() {
        Map<String, String> kv = new LinkedHashMap<>();
        kv.put("GRAVITY_SERVE_WANT", "1");
        writeEnv(kv);
        appendLog("gravity-server");
        boolean desktopUp = procCmdContains("java GravityDesktop");
        if (!desktopUp) launchGravityDesktop();
        if (status != null) {
            status.setText(desktopUp
                ? " gravity-server → Desktop → serve  "
                : " launching Desktop → serve  ");
        }
    }

    void launchGravityDesktop() {
        File run = firstExisting(
            new File(System.getProperty("user.dir"), "../GravityDesktop/run.sh"),
            new File(System.getProperty("user.home"), "Projects/GravityDesktop/run.sh"),
            new File(System.getProperty("user.home"), "Downloads/GravityDesktop/run.sh"));
        if (run == null) {
            JOptionPane.showMessageDialog(frame,
                "GravityDesktop run.sh not found under ~/Projects or ~/Downloads.",
                "gravity-server", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            ProcessBuilder pb = new ProcessBuilder("/bin/bash", run.getAbsolutePath());
            pb.directory(run.getParentFile());
            String display = System.getenv("DISPLAY");
            pb.environment().put("DISPLAY", display == null || display.isBlank() ? ":0" : display);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.start();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(frame, "GravityDesktop launch failed: " + ex.getMessage());
        }
    }

    static File firstExisting(File... files) {
        for (File f : files) {
            if (f != null && f.isFile()) return f;
        }
        return null;
    }

    /** Match a live command line. The needle must not appear in this method's own process name. */
    static boolean procCmdContains(String needle) {
        File[] pids = new File("/proc").listFiles(f -> f.getName().chars().allMatch(Character::isDigit));
        if (pids == null) return false;
        for (File pid : pids) {
            try {
                byte[] raw = Files.readAllBytes(new File(pid, "cmdline").toPath());
                String cmd = new String(raw, StandardCharsets.UTF_8).replace('\0', ' ');
                if (cmd.contains(needle)) return true;
            } catch (Exception ignore) {}
        }
        return false;
    }

    static void writeEnv(Map<String, String> kv) {
        ENV.getParentFile().mkdirs();
        Map<String, String> all = new LinkedHashMap<>();
        if (ENV.isFile()) {
            try (BufferedReader br = new BufferedReader(new FileReader(ENV))) {
                String ln;
                while ((ln = br.readLine()) != null) {
                    int eq = ln.indexOf('=');
                    if (eq > 0) all.put(ln.substring(0, eq), ln.substring(eq + 1));
                }
            } catch (Exception ignore) {}
        }
        all.putAll(kv);
        all.entrySet().removeIf(e -> e.getValue() == null || e.getValue().isEmpty());
        try (PrintWriter pw = new PrintWriter(new FileWriter(ENV, false))) {
            for (Map.Entry<String, String> e : all.entrySet()) {
                String k = e.getKey().toUpperCase();
                if (SECRET_ENV.contains(e.getKey()) || k.contains("PASS") || k.contains("COOKIE") || k.contains("TOKEN")) continue;
                pw.println(e.getKey() + "=" + e.getValue());
            }
        } catch (Exception ignore) {}
        try {
            Set<PosixFilePermission> mode = EnumSet.of(
                PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(ENV.toPath(), mode);
        } catch (Exception ignore) {}
    }

    /** Ledger row: live flag + nonlineari LAN address. No tunnel provider, no Astrill IP. */
    void appendLog(String path) {
        if (probe.lanIp == null) probe.scan();
        String ip = nonlineariIp();
        LOG.getParentFile().mkdirs();
        String line = "{\"ts\":\"" + Instant.now() + "\",\"live\":" + (probe.lan ? "true" : "false")
            + ",\"ip\":\"" + ip + "\",\"alias\":\"nonlineari\",\"path\":\"" + path
            + "\",\"app\":\"GravitySwitcher\"}\n";
        try { Files.writeString(LOG.toPath(), line, StandardCharsets.UTF_8,
            StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (Exception ignore) {}
    }

    /** Live LAN address for alias nonlineari. Never a 198.18 Astrill tunnel address. */
    String nonlineariIp() {
        String ip = probe.lanIp;
        if (ip == null || ip.startsWith("198.18.")) return "";
        return ip;
    }

    void clearAstrillFromPipeline() {
        String prov = envGet("GRAVITY_VPN_PROVIDER").toLowerCase();
        if (!prov.contains("astrill")) return;
        Map<String, String> kv = new LinkedHashMap<>();
        kv.put("GRAVITY_VPN_PROVIDER", "auto");
        kv.put("GRAVITY_USE_VPN", "0");
        kv.put("GRAVITY_OVERLAY", "direct");
        writeEnv(kv);
    }

    volatile boolean refreshBusy;

    /** Probe off the window thread. The anti-agency port is not part of this tick. */
    void requestRefresh() {
        if (refreshBusy || frame == null) return;
        refreshBusy = true;
        int hz = horizonsPort();
        new Thread(() -> {
            Probe next = new Probe();
            next.scan();
            next.horizons = Probe.tcp("127.0.0.1", hz);
            SwingUtilities.invokeLater(() -> {
                probe = next;
                refresh();
                refreshBusy = false;
            });
        }, "gs-refresh").start();
    }

    void refresh() {
        if (hzTelnet != null) hzTelnet.setText(horizonsTelnetLine());
        String head = triggerNote == null || triggerNote.isEmpty() ? "" : triggerNote + "  ·  ";
        status.setText(" " + head + probe.summary() + "  ");
        paintTriggers();
        String v = model.verdict(probe);
        verdict.setText(" Verdict: " + v + "   ·   NNLR loss " + String.format("%.4f", model.loss));
        boolean bad = v.contains("UNSTACK") || v.contains("403");
        verdict.setBackground(bad ? ERR : PANEL);
        verdict.setForeground(bad ? TEXT : ACCENT);
        if (catalog != null) {
            DefaultTableModel m = (DefaultTableModel) catalog.getModel();
            m.setRowCount(0);
            for (String[] s : SKUS) {
                String live = liveFor(s[3], s[0]);
                m.addRow(new Object[]{s[0], s[1], s[3], live, nonlineariIp()});
            }
        }
        if (section9 != null) {
            DefaultTableModel m = (DefaultTableModel) section9.getModel();
            m.setRowCount(0);
            String live = probe.lan ? "live" : "down";
            String ip = nonlineariIp();
            for (String[] plate : SECTION9) {
                m.addRow(new Object[]{plate[0], plate[1], plate[2], REPRESENTATION, live, ip});
            }
        }
        if (diagram != null) diagram.setText(diagramText());
        if (nnlr != null) nnlr.setText(model.report(probe));
        if (security != null) security.setText(securityReport());
        if (ledger != null) ledger.setText(tailLog());
    }

    String securityReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("LEN security  ·  notebook: encryption NFS · firewall WiFi UIDC · PGP systematic\n");
        sb.append("Same desk as financial terminal Research view — audit, not a password store.\n\n");
        sb.append("Stacked VPN:     ").append("stacked".equals(probe.provider) ? "FAIL — disconnect one" : "ok (" + probe.provider + ")\n");
        sb.append("Astrill pipeline ").append("ignored — not a source address\n");
        sb.append("nonlineari IP    ").append(nonlineariIp().isEmpty() ? "—\n" : nonlineariIp() + "\n");
        sb.append("System Tor :9050 ").append(probe.tor ? "up (not Brave :9150)\n" : "down — overlay Tor needs `tor` package\n");
        sb.append("Brave Tor :9150  ").append(Probe.tcp("127.0.0.1", 9150) ? "up (ignored by Switcher)\n" : "down (good)\n");
        sb.append("SSH SOCKS :1080  ").append(probe.ssh ? "up  " + SSH_PROXY + "\n" : "down\n");
        String hop = envGet("GRAVITY_SSH_HOST").trim();
        if (!hop.isEmpty()) {
            sb.append("SSH host         ").append(hop);
            sb.append(sshHostOk(hop) ? "\n" : " — this machine is not a hop\n");
        }
        sb.append("I2P :4444/:4447  ").append(probe.i2p ? "up\n" : "down\n");
        sb.append("Tailscale        ").append(probe.tailscale
            ? "up  " + (probe.tsIp == null ? "tailscale0" : probe.tsIp + "  tailscale0") + "\n"
            : "down — tailscale0 not up\n");
        sb.append("Firewall         ").append(probe.firewall
            ? probe.firewallName + " active\n"
            : "down — ufw, firewalld, and nftables inactive\n");
        sb.append("Horizons stunnel ").append(probe.horizons
            ? ":" + horizonsPort() + " up — telnet 127.0.0.1 " + horizonsPort() + "\n"
            : "down — Case → Horizons\n");
        sb.append("JPL stunnel conf  ").append(JPL_STUNNEL_CONF.getAbsolutePath()).append('\n');
        sb.append("gravity-server   ").append(Probe.tcp("127.0.0.1", 4242) ? ":4242 live\n" : ":4242 down — Case → gravity-server ON\n");
        sb.append("gravity-serve    ").append(Probe.tcp("127.0.0.1", 8766) ? ":8766 live\n" : ":8766 down — Switcher → Desktop → serve\n");
        sb.append("\nFiles (expect mode 600):\n");
        sb.append(fileModeLine(ENV));
        sb.append(fileModeLine(LOG));
        sb.append(fileModeLine(HMAC_KEY));
        sb.append("\nCase buttons write the lock file. Switcher starts the SSH tunnel. Desktop applies the other routes.\n");
        sb.append("Env lock never writes cookies/passwords. Apply path turns that lane on.\n");
        return sb.toString();
    }

    static String fileModeLine(File f) {
        if (!f.isFile()) return "  missing  " + f.getAbsolutePath() + "\n";
        try {
            Set<PosixFilePermission> p = Files.getPosixFilePermissions(f.toPath());
            boolean world = p.contains(PosixFilePermission.OTHERS_READ)
                || p.contains(PosixFilePermission.OTHERS_WRITE)
                || p.contains(PosixFilePermission.GROUP_READ)
                || p.contains(PosixFilePermission.GROUP_WRITE);
            return "  " + (world ? "OPEN  " : "0600  ") + f.getAbsolutePath() + "\n";
        } catch (Exception e) {
            return "  ?     " + f.getAbsolutePath() + "\n";
        }
    }

    String liveFor(String lane, String cat) {
        switch (lane) {
            case "internet": return probe.lan ? "live" : "down";
            case "vpn":
                return probe.surf ? "live" : "down";
            case "tor": return probe.tor ? "live" : "down";
            case "i2p": return probe.i2p ? "live" : "down";
            case "ssh": return probe.ssh ? "live" : "down";
            case "tailscale": return probe.tailscale ? "live" : "down";
            case "firewall": return probe.firewall ? "live" : "down";
            case "stunnel": return probe.horizons ? "live" : "down";
            default: return "—";
        }
    }

    String diagramText() {
        return ""
            + "  FINANCIAL PLANNING              NETWORK PLANNING\n"
            + "  NLS SKUs / vinyl levers         PATH SKUs / overlay levers\n"
            + "  capital packets ──┐             WAN/LAN packets ──┐\n"
            + "                    ▼                                ▼\n"
            + "         ┌─────────────────────┐          ┌─────────────────────┐\n"
            + "         │ Centre Net Transfer │   ≡      │ Centre Path Transfer│\n"
            + "         └─────────────────────┘          └──────────┬──────────┘\n"
            + "                                                     │\n"
            + "         INET[" + yn(probe.lan) + "]  VPN-S[" + yn(probe.surf)
            + "]  TOR[" + yn(probe.tor)
            + "]  I2P[" + yn(probe.i2p) + "]  SSH[" + yn(probe.ssh) + "]\n"
            + "         TS[" + yn(probe.tailscale) + "]  FW[" + yn(probe.firewall)
            + "]  HZ[" + yn(probe.horizons)
            + "]  " + (probe.firewall ? probe.firewallName : "no firewall")
            + (probe.tsIp == null ? "" : "   ts=" + probe.tsIp) + "\n"
            + "         astrill=ignored   stacked=" + probe.provider
            + "   nonlineari=" + (nonlineariIp().isEmpty() ? "—" : nonlineariIp()) + "\n"
            + "         section9: " + SECTION9.length + " plates, each " + REPRESENTATION
            + (section9Ok() ? "  (unit ok)\n" : "  (unit broken)\n")
            + "         lock file: " + ENV.getAbsolutePath() + "\n"
            + "         log:       " + LOG.getAbsolutePath() + "\n"
            + "\n"
            + "  Same verdict grammar: HOLD / CUT / SEEK  →  HOLD DIRECT / UNSTACK / USE TOR / SSH FOR YT\n"
            + "  Case toggles write the trigger. Switcher starts Surfshark, SSH, and Horizons. Desktop moves the route.\n";
    }

    static String yn(boolean b) { return b ? "ON " : "off"; }
    static String nvl(String s) { return s == null ? "—" : s; }

    String tailLog() {
        if (!LOG.isFile()) return "(empty ledger — Apply a path)\n";
        try {
            List<String> lines = Files.readAllLines(LOG.toPath());
            int from = Math.max(0, lines.size() - 80);
            StringBuilder sb = new StringBuilder();
            sb.append("Ledger · live + nonlineari IP (Astrill rows omitted)\n\n");
            int shown = 0;
            for (int i = from; i < lines.size(); i++) {
                String ln = lines.get(i);
                if (ln.contains("\"provider\":\"astrill\"") || ln.contains("198.18.")) continue;
                sb.append(ln).append('\n');
                shown++;
            }
            if (shown == 0) sb.append("(no live entries)\n");
            return sb.toString();
        } catch (Exception e) {
            return e.getMessage();
        }
    }

    /* —— live probe (system, not Brave) —— */
    static final class Probe {
        boolean lan, vpn, astrill, surf, tor, i2p, ssh, tailscale, firewall, horizons;
        String lanIp, tunIp, tsIp, firewallName = "none", provider = "none";
        void scan() {
            lan = false; vpn = false; astrill = false; surf = false; tailscale = false;
            lanIp = null; tunIp = null; tsIp = null;
            Set<String> names = new HashSet<>();
            try {
                Process p = new ProcessBuilder("ip", "-4", "-o", "addr", "show").start();
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String ln;
                while ((ln = br.readLine()) != null) {
                    String[] a = ln.trim().split("\\s+");
                    if (a.length < 4) continue;
                    String name = a[1];
                    String ip = a[3].split("/")[0];
                    if (name.startsWith("lo")) continue;
                    names.add(name.toLowerCase());
                    if (name.startsWith("en") || name.startsWith("wl") || name.startsWith("eth")) {
                        lan = true; lanIp = ip;
                    }
                    if (name.startsWith("tun") || name.toLowerCase().contains("astrill")) {
                        vpn = true; astrill = true; tunIp = ip;
                    }
                    if (name.toLowerCase().contains("surfshark")) {
                        vpn = true; surf = true; if (tunIp == null) tunIp = ip;
                    }
                    if (name.toLowerCase().contains("tailscale")) {
                        tailscale = true;
                        tsIp = ip;
                    }
                }
                p.waitFor();
            } catch (Exception ignore) {}
            if (!surf) surf = surfsharkIfaceUp();
            if (surf) vpn = true;
            if (surf && astrill) provider = "stacked";
            else if (surf) provider = "surfshark";
            else if (astrill) provider = "astrill";
            else provider = "none";
            tor = tcp("127.0.0.1", 9050);
            i2p = tcp("127.0.0.1", 4444) || tcp("127.0.0.1", 4447);
            ssh = tcp("127.0.0.1", 1080);
            horizons = tcp("127.0.0.1", 6775);
            scanFirewall();
        }
        void scanFirewall() {
            firewall = false;
            firewallName = "none";
            String[] units = {"ufw", "firewalld", "nftables"};
            try {
                Process p = new ProcessBuilder("systemctl", "is-active", "ufw", "firewalld", "nftables").start();
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                for (String unit : units) {
                    String state = br.readLine();
                    if ("active".equals(state)) {
                        firewall = true;
                        firewallName = unit;
                        break;
                    }
                }
                p.waitFor();
            } catch (Exception ignore) {}
        }
        String summary() {
            String vpn = "astrill".equals(provider) ? "ignored" : provider;
            String ip = lanIp == null || lanIp.startsWith("198.18.") ? "—" : lanIp;
            return "live=" + yn(lan) + " nonlineari=" + ip + " vpn=" + vpn
                + " tor=" + yn(tor) + " i2p=" + yn(i2p) + " ssh=" + yn(ssh)
                + " ts=" + yn(tailscale) + " fw=" + yn(firewall) + " hz=" + yn(horizons);
        }
        static boolean tcp(String host, int port) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(host, port), 250);
                return true;
            } catch (Exception e) { return false; }
        }
    }

    /**
     * NNLR — same role as NLS-Terminals OLS on vinyl cycles.
     * Linear neuron (OLS) + one hidden layer (sigmoid) for path success.
     * Features: inet, vpn, tor, i2p, stacked, lan.
     */
    static final class NNLR {
        double[] w = new double[7]; // bias + 6
        double[][] wh = new double[4][7];
        double[] wo = new double[5];
        double loss = 1;
        void trainSynthetic() {
            // 48 synthetic HK network cycles (mirrors 48 vinyl cycles)
            Random rng = new Random(13);
            List<double[]> X = new ArrayList<>();
            List<Double> y = new ArrayList<>();
            for (int i = 0; i < 48; i++) {
                double inet = rng.nextBoolean() ? 1 : 0;
                double vpn = rng.nextDouble() < 0.3 ? 1 : 0;
                double tor = rng.nextDouble() < 0.2 ? 1 : 0;
                double i2p = rng.nextDouble() < 0.1 ? 1 : 0;
                double stacked = (vpn > 0 && rng.nextDouble() < 0.15) ? 1 : 0;
                double lan = inet;
                double[] x = {1, inet, vpn, tor, i2p, stacked, lan};
                // success: internet+lan good; stacked bad; tor ok for onion not yt; vpn ok if not stacked
                double ok = 0.55 * inet + 0.2 * lan + 0.15 * vpn + 0.1 * tor - 0.7 * stacked - 0.05 * i2p;
                ok = 1.0 / (1.0 + Math.exp(-ok));
                X.add(x);
                y.add(ok);
            }
            ols(X, y);
            trainHidden(X, y, 80);
        }
        void ols(List<double[]> X, List<Double> y) {
            int n = X.size(), p = 7;
            double[][] xtx = new double[p][p];
            double[] xty = new double[p];
            for (int i = 0; i < n; i++) {
                double[] x = X.get(i);
                double yi = y.get(i);
                for (int a = 0; a < p; a++) {
                    xty[a] += x[a] * yi;
                    for (int b = 0; b < p; b++) xtx[a][b] += x[a] * x[b];
                }
            }
            for (int i = 0; i < p; i++) xtx[i][i] += 1e-4;
            w = solve(xtx, xty);
            loss = 0;
            for (int i = 0; i < n; i++) {
                double e = predictLin(X.get(i)) - y.get(i);
                loss += e * e;
            }
            loss /= n;
        }
        void trainHidden(List<double[]> X, List<Double> y, int epochs) {
            Random rng = new Random(42);
            for (int h = 0; h < 4; h++)
                for (int j = 0; j < 7; j++) wh[h][j] = (rng.nextDouble() - 0.5) * 0.2;
            Arrays.fill(wo, 0.1);
            double lr = 0.05;
            for (int ep = 0; ep < epochs; ep++) {
                for (int i = 0; i < X.size(); i++) {
                    double[] x = X.get(i);
                    double[] hact = new double[4];
                    for (int h = 0; h < 4; h++) {
                        double s = 0;
                        for (int j = 0; j < 7; j++) s += wh[h][j] * x[j];
                        hact[h] = 1.0 / (1.0 + Math.exp(-s));
                    }
                    double yhat = wo[0];
                    for (int h = 0; h < 4; h++) yhat += wo[h + 1] * hact[h];
                    double err = yhat - y.get(i);
                    wo[0] -= lr * err;
                    for (int h = 0; h < 4; h++) {
                        wo[h + 1] -= lr * err * hact[h];
                        double dh = err * wo[h + 1] * hact[h] * (1 - hact[h]);
                        for (int j = 0; j < 7; j++) wh[h][j] -= lr * dh * x[j];
                    }
                }
            }
        }
        double predictLin(double[] x) {
            double s = 0;
            for (int i = 0; i < w.length && i < x.length; i++) s += w[i] * x[i];
            return s;
        }
        double predictNN(double[] x) {
            double yhat = wo[0];
            for (int h = 0; h < 4; h++) {
                double s = 0;
                for (int j = 0; j < 7; j++) s += wh[h][j] * x[j];
                yhat += wo[h + 1] / (1.0 + Math.exp(-s));
            }
            return yhat;
        }
        double[] feat(Probe p) {
            return new double[]{1, p.lan ? 1 : 0, p.vpn ? 1 : 0, p.tor ? 1 : 0,
                p.i2p ? 1 : 0, "stacked".equals(p.provider) ? 1 : 0, p.lan ? 1 : 0};
        }
        String verdict(Probe p) {
            if ("stacked".equals(p.provider)) return "UNSTACK";
            double[] x = feat(p);
            double nn = predictNN(x);
            if (!p.lan) return "SEEK LAN";
            if (p.surf) return "SSH FOR YT";
            if (p.tor && nn < 0.45) return "HOLD DIRECT";
            if (p.tor) return "USE TOR";
            return "HOLD DIRECT";
        }
        String report(Probe p) {
            String[] names = {"bias", "inet", "vpn", "tor", "i2p", "stacked", "lan"};
            StringBuilder sb = new StringBuilder();
            sb.append("NNLR engine  ·  OLS weights + 4-neuron hidden LR\n");
            sb.append("Trained on 48 synthetic HK network cycles (same count as vinyl OLS).\n\n");
            sb.append(String.format("MSE loss  %.5f\n", loss));
            sb.append(String.format("linear ŷ  %.3f    neuronet ŷ  %.3f\n\n", predictLin(feat(p)), predictNN(feat(p))));
            sb.append("Feature weights (OLS):\n");
            for (int i = 0; i < names.length; i++) {
                sb.append(String.format("  %-10s  %+.4f\n", names[i], w[i]));
            }
            sb.append("\nLive features: ").append(Arrays.toString(feat(p))).append('\n');
            sb.append("Verdict grammar matches financial terminal:\n");
            sb.append("  PRESS ≡ USE path   ·  HOLD CIRCULATING ≡ HOLD DIRECT\n");
            sb.append("  CUT INJECTIONS ≡ UNSTACK   ·  SEEK CONTRACTS ≡ SSH FOR YT / SEEK LAN\n");
            return sb.toString();
        }
        static double[] solve(double[][] a, double[] b) {
            int n = b.length;
            double[][] m = new double[n][n + 1];
            for (int i = 0; i < n; i++) {
                System.arraycopy(a[i], 0, m[i], 0, n);
                m[i][n] = b[i];
            }
            for (int i = 0; i < n; i++) {
                int piv = i;
                for (int r = i + 1; r < n; r++) if (Math.abs(m[r][i]) > Math.abs(m[piv][i])) piv = r;
                double[] tmp = m[i]; m[i] = m[piv]; m[piv] = tmp;
                double d = m[i][i];
                if (Math.abs(d) < 1e-12) continue;
                for (int c = i; c <= n; c++) m[i][c] /= d;
                for (int r = 0; r < n; r++) if (r != i) {
                    double f = m[r][i];
                    for (int c = i; c <= n; c++) m[r][c] -= f * m[i][c];
                }
            }
            double[] x = new double[n];
            for (int i = 0; i < n; i++) x[i] = m[i][n];
            return x;
        }
    }

    /** Metal chrome in the GravityDesktop Visualist palette. */
    static final class VisualistTheme extends DefaultMetalTheme {
        private final ColorUIResource bg = new ColorUIResource(BG);
        private final ColorUIResource panel = new ColorUIResource(PANEL);
        private final ColorUIResource field = new ColorUIResource(FIELD);
        private final ColorUIResource accent = new ColorUIResource(ACCENT);
        private final ColorUIResource text = new ColorUIResource(TEXT);
        private final ColorUIResource muted = new ColorUIResource(MUTED);

        @Override public String getName() { return "NLS Visualist"; }
        @Override protected ColorUIResource getPrimary1() { return field; }
        @Override protected ColorUIResource getPrimary2() { return accent; }
        @Override protected ColorUIResource getPrimary3() { return panel; }
        @Override protected ColorUIResource getSecondary1() { return field; }
        @Override protected ColorUIResource getSecondary2() { return panel; }
        @Override protected ColorUIResource getSecondary3() { return panel; }
        @Override public ColorUIResource getWindowBackground() { return bg; }
        @Override public ColorUIResource getControl() { return panel; }
        @Override public ColorUIResource getControlTextColor() { return text; }
        @Override public ColorUIResource getSystemTextColor() { return text; }
        @Override public ColorUIResource getUserTextColor() { return text; }
        @Override public ColorUIResource getInactiveControlTextColor() { return muted; }
        @Override public ColorUIResource getWindowTitleBackground() { return bg; }
        @Override public ColorUIResource getWindowTitleForeground() { return text; }
        @Override public ColorUIResource getWindowTitleInactiveBackground() { return bg; }
        @Override public ColorUIResource getWindowTitleInactiveForeground() { return muted; }
        @Override public ColorUIResource getMenuBackground() { return panel; }
        @Override public ColorUIResource getMenuForeground() { return text; }
        @Override public ColorUIResource getMenuSelectedBackground() { return field; }
        @Override public ColorUIResource getMenuSelectedForeground() { return accent; }
        @Override public ColorUIResource getFocusColor() { return accent; }
        @Override public ColorUIResource getDesktopColor() { return bg; }
        @Override public ColorUIResource getTextHighlightColor() { return accent; }
        @Override public ColorUIResource getHighlightedTextColor() { return bg; }
        @Override public ColorUIResource getControlHighlight() { return panel; }
        @Override public ColorUIResource getControlShadow() { return field; }
        @Override public ColorUIResource getControlDarkShadow() { return bg; }
        @Override public ColorUIResource getPrimaryControl() { return panel; }
        @Override public ColorUIResource getPrimaryControlShadow() { return field; }
        @Override public ColorUIResource getPrimaryControlDarkShadow() { return bg; }
        @Override public ColorUIResource getPrimaryControlHighlight() { return accent; }
        @Override public ColorUIResource getPrimaryControlInfo() { return text; }
    }
}
