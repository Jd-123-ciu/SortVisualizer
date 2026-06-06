package DataStr.sort.CompensiveTest;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.*;

/**
 * 企业级双引擎可视化排序系统 v3.0
 *
 * ── 修复日志 ─────────────────────────────────────────────────────────────
 * [FIX-01] 读取阶段：跳过 # // 注释行，剥离 JSON [] 括号，逐 token try-catch，彻底消灭 NumberFormatException
 * [FIX-02] 内存优化：预扫行数 → 直接 int[] 分配，避免 ArrayList<Integer> 装箱
 * [FIX-03] 新增取消机制：AtomicBoolean cancelFlag + "中止" 按钮
 * [FIX-04] 排序进度实时更新：每完成 1% 的迭代推送一次进度
 * [FIX-05] 大数据预警：超 20 万条自动弹窗提示算法选择，提供智能切换
 * [FIX-06] 多格式输出：txt / csv / json 三种格式按需导出
 * [FIX-07] 完整文件校验：路径存在性 / 可读性 / 预估内存
 * [FIX-08] 任务完成统计报告：条数 / 排序耗时 / 总耗时 / 最小值 / 最大值 / 中位数
 * [FIX-09] 图形重构：移除全部 Emoji 与高码位字符，改为 Graphics2D 原生几何图形，彻底解决方块乱码
 * [FIX-10] 显示完整度增强：极速面板增加「极速模式：24」标识；日志控制台自动换行
 * [FIX-11] 修复输出格式下拉框显示不全（被压缩为“田”字）的问题，强制设置最小宽度并允许水平拉伸
 * [FIX-12] 增加稳定性显示：在顶栏显示当前算法的稳定性，并在极速处理报告末尾输出稳定性
 * ─────────────────────────────────────────────────────────────────────────
 */
public class SortVisualizer extends JFrame {

    // ── 颜色主题 ─────────────────────────────────────────────────────────────
    static final Color BG_ROOT       = new Color(10, 12, 20);
    static final Color BG_SIDEBAR    = new Color(14, 17, 28);
    static final Color BG_CARD       = new Color(20, 24, 38);
    static final Color BG_DEEP       = new Color(15, 18, 30);
    static final Color ACCENT_INDIGO = new Color(99, 102, 241);
    static final Color ACCENT_VIOLET = new Color(139, 92, 246);
    static final Color ACCENT_CYAN   = new Color(6, 182, 212);
    static final Color ACCENT_GREEN  = new Color(16, 185, 129);
    static final Color ACCENT_AMBER  = new Color(245, 158, 11);
    static final Color ACCENT_RED    = new Color(239, 68, 68);
    static final Color TEXT_PRI      = new Color(248, 250, 252);
    static final Color TEXT_SEC      = new Color(148, 163, 184);
    static final Color TEXT_DIM      = new Color(71, 85, 105);
    static final Color BORDER        = new Color(30, 36, 56);
    static final Color BAR_DEFAULT   = new Color(79, 84, 190);
    static final Color BAR_COMPARING = new Color(245, 158, 11);
    static final Color BAR_SORTED    = new Color(16, 185, 129);
    static final Color BAR_ACTIVE    = new Color(239, 68, 68);

    private static final String FONT_CN   = firstAvailableFont("Microsoft YaHei UI", "Microsoft YaHei", "微软雅黑", "Noto Sans CJK SC", "SimHei", "SimSun", "Dialog");
    private static final String FONT_UI   = firstAvailableFont("Segoe UI", "Arial", "Dialog");
    private static final String FONT_MONO = firstAvailableFont("Consolas", "Cascadia Mono", "Courier New", "Monospaced");

    // ── 全局状态 ─────────────────────────────────────────────────────────────
    private int[]       array;
    private int[]       colorState;
    private List<int[]> sortSteps;
    private List<int[]> colorSteps;
    private List<String> stepMessages;  // [FIX-14] 每步操作说明
    private int         currentStep     = 0;
    private boolean     isRunning       = false;
    private static final int BASE_ANIM_DELAY = 200;
    private int         animDelay       = BASE_ANIM_DELAY;
    private String      currentCategory = "";
    private String      currentSortType = "";
    private boolean     isVisualMode    = true;

    private static final Map<String, AlgorithmInfo> ALGORITHM_INFO = createAlgorithmInfo();

    // ── UI 组件 ──────────────────────────────────────────────────────────────
    private CardLayout          centerCardLayout;
    private JPanel              centerCards;
    private VisualizationPanel  vizPanel;
    private ProcessPanel        processPanel;
    private JPanel              subMenuPanel;
    private JLabel              statusLabel;
    private JLabel              stepLabel;
    private JLabel              arraySizeLabel;
    private JLabel              complexityLabel;
    private JLabel              stabilityLabel;      // [FIX-12] 稳定性标签
    private JTextField          inputField;
    private JButton             startPauseBtn;
    private javax.swing.Timer   animTimer;
    private JButton             modeVisualBtn, modeProcessBtn;

    private final List<SidebarButton> sidebarButtons = new ArrayList<>();

    private static String firstAvailableFont(String... preferred) {
        Set<String> installed = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String name : preferred) {
            if (installed.contains(name)) return name;
        }
        return "Dialog";
    }

    private static Font cnFont(int style, int size) {
        return new Font(FONT_CN, style, size);
    }

    private static Font uiFont(int style, int size) {
        return new Font(FONT_UI, style, size);
    }

    private static Font monoFont(int style, int size) {
        return new Font(FONT_MONO, style, size);
    }

    private static Map<String, AlgorithmInfo> createAlgorithmInfo() {
        Map<String, AlgorithmInfo> info = new LinkedHashMap<>();
        info.put("直接插入排序", new AlgorithmInfo("O(n²)", "稳定"));
        info.put("折半插入排序", new AlgorithmInfo("O(n²)", "稳定"));
        info.put("希尔排序",     new AlgorithmInfo("O(n·logn)", "不稳定"));
        info.put("冒泡排序",     new AlgorithmInfo("O(n²)", "稳定"));
        info.put("快速排序",     new AlgorithmInfo("O(n·logn)", "不稳定"));
        info.put("直接选择排序", new AlgorithmInfo("O(n²)", "不稳定"));
        info.put("堆排序",       new AlgorithmInfo("O(n·logn)", "不稳定"));
        info.put("归并排序",     new AlgorithmInfo("O(n·logn)", "稳定"));
        info.put("基数排序",     new AlgorithmInfo("O(d·(n+r))", "稳定"));
        return Collections.unmodifiableMap(info);
    }

    private static final class AlgorithmInfo {
        final String complexity;
        final String stability;

        AlgorithmInfo(String complexity, String stability) {
            this.complexity = complexity;
            this.stability = stability;
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    public SortVisualizer() {
        super("企业级双引擎排序系统  ·  Dual-Engine Algorithm Platform");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1440, 900);
        setMinimumSize(new Dimension(1200, 750));
        setLocationRelativeTo(null);
        setBackground(BG_ROOT);
        initUI();
        generateRandomArray(24);
    }

    private void initUI() {
        GradientPanel root = new GradientPanel(BG_ROOT, BG_DEEP, true);
        root.setLayout(new BorderLayout());
        setContentPane(root);
        root.add(buildHeader(),  BorderLayout.NORTH);
        root.add(buildSidebar(), BorderLayout.WEST);
        root.add(buildCenter(),  BorderLayout.CENTER);
    }

    // ── 顶栏 ─────────────────────────────────────────────────────────────────
    private JPanel buildHeader() {
        JPanel h = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setPaint(new GradientPaint(0,0,new Color(20,18,60),getWidth(),0,BG_DEEP));
                g2.fillRect(0,0,getWidth(),getHeight());
                g2.setColor(new Color(99,102,241,70));
                g2.drawLine(0,getHeight()-1,getWidth(),getHeight()-1);
            }
        };
        h.setOpaque(false);
        h.setPreferredSize(new Dimension(0, 85));
        h.setBorder(BorderFactory.createEmptyBorder(0,28,0,28));

        // 左侧 Logo（替换 Emoji）
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 0));
        left.setOpaque(false);

        JPanel spark = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(ACCENT_INDIGO);
                int cx = getWidth()/2, cy = getHeight()/2;
                Polygon p = new Polygon();
                p.addPoint(cx+5, cy-12); p.addPoint(cx-5, cy+2); p.addPoint(cx, cy+2);
                p.addPoint(cx-4, cy+12); p.addPoint(cx+6, cy-2); p.addPoint(cx, cy-2);
                g2.fillPolygon(p);
            }
        };
        spark.setPreferredSize(new Dimension(30, 30));
        spark.setOpaque(false);
        left.add(spark);

        JPanel titles = new JPanel(new GridLayout(2,1,0,2));
        titles.setOpaque(false);
        JLabel t1 = new JLabel("企业级双引擎排序系统");
        t1.setFont(cnFont(Font.BOLD, 26));
        t1.setForeground(TEXT_PRI);
        JLabel t2 = new JLabel("Dual-Engine Algorithm Platform  v3.0");
        t2.setFont(uiFont(Font.PLAIN, 13));
        t2.setForeground(ACCENT_INDIGO);
        titles.add(t1); titles.add(t2);
        left.add(titles);
        h.add(left, BorderLayout.WEST);

        // 右侧状态
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 18, 0));
        right.setOpaque(false);
        complexityLabel = new JLabel("");
        complexityLabel.setFont(cnFont(Font.BOLD, 15));
        complexityLabel.setForeground(ACCENT_CYAN);
        right.add(complexityLabel);
        // [FIX-12] 增加稳定性标签
        stabilityLabel = new JLabel("");
        stabilityLabel.setFont(cnFont(Font.PLAIN, 14));
        stabilityLabel.setForeground(ACCENT_AMBER);
        stabilityLabel.setBorder(BorderFactory.createEmptyBorder(0,12,0,12));
        right.add(stabilityLabel);
        statusLabel = pill("就绪", ACCENT_GREEN);
        right.add(statusLabel);
        h.add(right, BorderLayout.EAST);
        return h;
    }

    // ── 侧边栏 ───────────────────────────────────────────────────────────────
    private JPanel buildSidebar() {
        JPanel bar = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                aa(g).setColor(BG_SIDEBAR);
                g.fillRect(0,0,getWidth(),getHeight());
                g.setColor(BORDER);
                g.drawLine(getWidth()-1,0,getWidth()-1,getHeight());
            }
        };
        bar.setLayout(new BoxLayout(bar, BoxLayout.Y_AXIS));
        bar.setPreferredSize(new Dimension(280, 0));
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(28,20,20,20));

        JLabel sec = new JLabel("SORT CATEGORY");
        sec.setFont(uiFont(Font.BOLD, 13));
        sec.setForeground(TEXT_DIM);
        sec.setBorder(BorderFactory.createEmptyBorder(0,8,0,0));
        bar.add(sec);
        bar.add(Box.createVerticalStrut(12));

        for (String[] c : new String[][]{
                {"插入排序","Insert Sort","down","true"},
                {"交换排序","Exchange Sort","swap","true"},
                {"选择排序","Selection Sort","circle","true"},
                {"归并排序","Merge Sort",   "merge","true"},
                {"基数排序","Radix Sort",   "grid","true"}}) {
            SidebarButton btn = new SidebarButton(c[0],c[1],c[2],"true".equals(c[3]));
            sidebarButtons.add(btn);
            bar.add(btn);
            bar.add(Box.createVerticalStrut(10));
        }
        bar.add(Box.createVerticalGlue());

        // 底部信息卡
        JPanel card = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(new Color(99,102,241,18));
                g2.fillRoundRect(0,0,getWidth(),getHeight(),12,12);
                g2.setColor(new Color(99,102,241,50));
                g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,12,12);
            }
        };
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        stepLabel      = infoLine("内存步骤:", "0 / 0");
        arraySizeLabel = infoLine("视觉元素:", "0");
        card.add(stepLabel);
        card.add(Box.createVerticalStrut(8));
        card.add(arraySizeLabel);
        bar.add(card);
        return bar;
    }

    // ── 中部 ─────────────────────────────────────────────────────────────────
    private JPanel buildCenter() {
        JPanel center = new JPanel(new BorderLayout(0,12));
        center.setOpaque(false);
        center.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));

        // topArea: mode toggle row on top, subMenuPanel below (full width)
        JPanel topArea = new JPanel(new BorderLayout(0, 8));
        topArea.setOpaque(false);

        // top row: mode toggle flush to the right
        JPanel modeRow = new JPanel(new BorderLayout());
        modeRow.setOpaque(false);
        modeRow.add(buildModeToggle(), BorderLayout.EAST);
        topArea.add(modeRow, BorderLayout.NORTH);

        subMenuPanel = buildSubMenuPanel();
        subMenuPanel.setVisible(false);
        topArea.add(subMenuPanel, BorderLayout.CENTER);
        center.add(topArea, BorderLayout.NORTH);

        centerCardLayout = new CardLayout();
        centerCards = new JPanel(centerCardLayout);
        centerCards.setOpaque(false);
        vizPanel     = new VisualizationPanel();
        processPanel = new ProcessPanel();
        centerCards.add(vizPanel,     "VISUAL");
        centerCards.add(processPanel, "PROCESS");
        center.add(centerCards, BorderLayout.CENTER);

        JPanel ctrl = buildControlPanel();
        center.add(ctrl, BorderLayout.SOUTH);

        modeVisualBtn.addActionListener(e -> {
            isVisualMode = true;
            modeVisualBtn.setForeground(Color.WHITE);
            modeProcessBtn.setForeground(TEXT_SEC);
            centerCardLayout.show(centerCards, "VISUAL");
            ctrl.setVisible(true);
            updateStatus("已切换至: 图形渲染引擎", ACCENT_CYAN);
            modeVisualBtn.getParent().repaint();
        });
        modeProcessBtn.addActionListener(e -> {
            isVisualMode = false;
            stopAnim();
            modeProcessBtn.setForeground(Color.WHITE);
            modeVisualBtn.setForeground(TEXT_SEC);
            centerCardLayout.show(centerCards, "PROCESS");
            ctrl.setVisible(false);
            processPanel.updateAlgorithmLabel();
            updateStatus("已切换至: 高性能执行引擎", ACCENT_AMBER);
            modeProcessBtn.getParent().repaint();
        });
        return center;
    }

    private JPanel buildModeToggle() {
        JPanel p = new JPanel(new GridLayout(1,2,4,0)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(new Color(22,25,40));
                g2.fillRoundRect(0,0,getWidth(),getHeight(),12,12);
                g2.setColor(new Color(50,55,80));
                g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,12,12);
                int w = getWidth()/2-4;
                if (isVisualMode) {
                    g2.setColor(new Color(99,102,241,100));
                    g2.fillRoundRect(4,4,w,getHeight()-8,8,8);
                } else {
                    g2.setColor(new Color(239,68,68,100));
                    g2.fillRoundRect(getWidth()/2+2,4,w,getHeight()-8,8,8);
                }
            }
        };
        p.setOpaque(false);
        p.setPreferredSize(new Dimension(280,50));
        p.setBorder(BorderFactory.createEmptyBorder(4,4,4,4));
        modeVisualBtn  = toggleBtn("图形渲染模式",  true);
        modeProcessBtn = toggleBtn("极速处理模式", false);
        p.add(modeVisualBtn); p.add(modeProcessBtn);
        return p;
    }

    private JButton toggleBtn(String text, boolean active) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setFont(cnFont(Font.BOLD, 13));
                g2.setColor(getForeground());
                FontMetrics fm = g2.getFontMetrics();
                int tw = fm.stringWidth(getText());
                int pad = 24;
                int startX = (getWidth() - tw - pad) / 2;
                int startY = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
                g2.drawString(getText(), startX + pad, startY);

                int cx = startX + pad/2 - 4, cy = getHeight()/2;
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (getText().contains("图形")) {
                    g2.drawArc(cx-6, cy-4, 12, 8, 0, 180);
                    g2.drawArc(cx-6, cy-4, 12, 8, 180, 180);
                    g2.fillOval(cx-2, cy-2, 4, 4);
                } else if (getText().contains("极速")) {
                    Polygon p = new Polygon();
                    p.addPoint(cx+2, cy-5); p.addPoint(cx-3, cy+1); p.addPoint(cx, cy+1);
                    p.addPoint(cx-2, cy+5); p.addPoint(cx+3, cy-1); p.addPoint(cx, cy-1);
                    g2.fillPolygon(p);
                }
            }
        };
        b.setForeground(active ? Color.WHITE : TEXT_SEC);
        b.setFocusPainted(false); b.setContentAreaFilled(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> b.getParent().repaint());
        return b;
    }

    private JPanel buildSubMenuPanel() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 12)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(new Color(28,30,52));
                g2.fillRoundRect(0,0,getWidth(),getHeight(),14,14);
            }
        };
        p.setOpaque(false);
        // No fixed preferredSize — panel sizes itself to content, never clips buttons
        return p;
    }

    private void refreshSubMenu(String category) {
        subMenuPanel.removeAll();
        JLabel crumb = new JLabel("  " + category + "  ›");
        crumb.setFont(cnFont(Font.BOLD, 16));
        crumb.setForeground(new Color(99,102,241,200));
        subMenuPanel.add(crumb);

        String[][] items; boolean[] on;
        switch (category) {
            case "插入排序":
                items = new String[][]{
                        {"直接插入排序","Direct Insert",  "O(n²)"},
                        {"折半插入排序","Binary Insert",  "O(n²)"},
                        {"希尔排序",    "Shell Sort",     "O(n·logn)"},
                };
                on = new boolean[]{true, true, true};
                break;
            case "交换排序":
                items = new String[][]{
                        {"冒泡排序","Bubble Sort", "O(n²)"},
                        {"快速排序","Quick Sort",  "O(n·logn)"},
                };
                on = new boolean[]{true, true};
                break;
            case "选择排序":
                items = new String[][]{
                        {"直接选择排序","Selection Sort", "O(n²)"},
                        {"堆排序",      "Heap Sort",      "O(n·logn)"},
                };
                on = new boolean[]{true, true};
                break;
            case "归并排序":
                items = new String[][]{
                        {"归并排序","Merge Sort","O(n·logn)"},
                };
                on = new boolean[]{true};
                break;
            case "基数排序":
                items = new String[][]{
                        {"基数排序","Radix Sort","O(d·(n+r))"},
                };
                on = new boolean[]{true};
                break;
            default:
                items = new String[][]{{"敬请期待","Coming Soon","-"}}; on = new boolean[]{false};
        }
        for (int i=0;i<items.length;i++) {
            final String name=items[i][0], eng=items[i][1], cmp=items[i][2]; final boolean en=on[i];
            SubMenuButton smb = new SubMenuButton(name, eng, cmp, en);
            if (en) smb.addActionListener(e -> selectSort(name, cmp));
            subMenuPanel.add(smb);
        }
        subMenuPanel.revalidate(); subMenuPanel.repaint();
    }

    private String getComplexity(String algoName) {
        AlgorithmInfo info = ALGORITHM_INFO.get(algoName);
        return info == null ? "—" : info.complexity;
    }

    // [FIX-12] 根据算法名称返回稳定性描述
    private String getStability(String algoName) {
        AlgorithmInfo info = ALGORITHM_INFO.get(algoName);
        return info == null ? "—" : info.stability;
    }

    private void selectSort(String name, String cmp) {
        currentSortType = name; stopAnim(); resetSteps();
        statusLabel.setText("已选: " + name); statusLabel.setForeground(ACCENT_CYAN);
        complexityLabel.setText("时间复杂度: " + cmp);
        // [FIX-12] 更新稳定性标签
        stabilityLabel.setText("稳定性: " + getStability(name));
        subMenuPanel.repaint();
        if (!isVisualMode) processPanel.updateAlgorithmLabel();
    }

    // ════════════════════════════════════════════════════════════════════════
    //  企业级极速处理面板  ProcessPanel
    // ════════════════════════════════════════════════════════════════════════
    class ProcessPanel extends JPanel {
        private JTextArea   logConsole;
        private JTextField  inFileField, outFileField;
        private JProgressBar progressBar;
        private JButton     startExecBtn, cancelBtn;
        private JLabel      algoNameLabel;
        private JComboBox<String> outFmtBox;
        private JLabel      speedModeLabel;   // [FIX-10] 极速模式标识

        // [FIX-03] 取消标志 - AtomicBoolean 保证线程安全
        private final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        private SwingWorker<Void,Object> currentWorker;

        ProcessPanel() {
            setOpaque(false);
            setLayout(new BorderLayout(20,20));
            setBorder(BorderFactory.createEmptyBorder(10,20,20,20));

            JPanel bg = new JPanel(new BorderLayout(0,16)) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = aa(g);
                    g2.setColor(BG_DEEP); g2.fillRoundRect(0,0,getWidth(),getHeight(),18,18);
                    g2.setColor(new Color(40,46,72)); g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,18,18);
                }
            };
            bg.setOpaque(false);
            bg.setBorder(BorderFactory.createEmptyBorder(24,36,32,36));
            add(bg, BorderLayout.CENTER);

            // ── 配置区 ─────────────────────────────────────────────────────
            JPanel cfg = new JPanel(new GridBagLayout());
            cfg.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(8,8,8,8); c.fill = GridBagConstraints.HORIZONTAL;

            // 算法名称
            c.gridy=0; c.gridx=0; c.weightx=0;
            cfg.add(ctrlLabel("当前算法引擎:"), c);
            c.gridx=1; c.weightx=1; c.gridwidth=2;
            algoNameLabel = new JLabel("等待选择算法...");
            algoNameLabel.setFont(cnFont(Font.BOLD, 17));
            algoNameLabel.setForeground(ACCENT_VIOLET);
            cfg.add(algoNameLabel, c);

            // [FIX-10][FIX-13] 极速模式标识：用 Graphics2D 绘制闪电图标，避免字符乱码
            c.gridx=3; c.weightx=0; c.gridwidth=1; c.anchor = GridBagConstraints.EAST;
            speedModeLabel = new JLabel("极速模式：24") {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = aa(g);
                    int iconW = 14, cy = getHeight() / 2;
                    g2.setColor(ACCENT_CYAN);
                    Polygon bolt = new Polygon();
                    bolt.addPoint(iconW - 3, cy - 7);
                    bolt.addPoint(iconW - 9, cy + 1);
                    bolt.addPoint(iconW - 5, cy + 1);
                    bolt.addPoint(iconW - 8, cy + 7);
                    bolt.addPoint(iconW - 2, cy - 1);
                    bolt.addPoint(iconW - 6, cy - 1);
                    g2.fillPolygon(bolt);
                    g2.setFont(getFont());
                    g2.setColor(getForeground());
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(getText(), iconW + 3,
                            (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                }
                @Override public Dimension getPreferredSize() {
                    FontMetrics fm = getFontMetrics(getFont());
                    return new Dimension(14 + 3 + fm.stringWidth(getText()) + 4, 26);
                }
            };
            speedModeLabel.setFont(cnFont(Font.BOLD, 13));
            speedModeLabel.setForeground(ACCENT_CYAN);
            speedModeLabel.setBorder(BorderFactory.createEmptyBorder(0,12,0,0));
            cfg.add(speedModeLabel, c);

            // 输入文件
            c.gridy=1; c.gridx=0; c.weightx=0; c.gridwidth=1; c.anchor = GridBagConstraints.WEST;
            cfg.add(ctrlLabel("源数据文件:"), c);
            c.gridx=1; c.weightx=1; c.gridwidth=2;
            inFileField = styledField("支持 .txt / .csv / .dat / .json  — 可包含注释行(#)、JSON数组、多分隔符");
            cfg.add(inFileField, c);
            c.gridx=3; c.weightx=0; c.gridwidth=1;
            JButton inBtn = fileBtn("浏览...");
            inBtn.addActionListener(e -> chooseFile(inFileField, false));
            cfg.add(inBtn, c);

            // 输出文件
            c.gridy=2; c.gridx=0; c.weightx=0;
            cfg.add(ctrlLabel("排序输出文件:"), c);
            c.gridx=1; c.weightx=1;
            outFileField = styledField("输出路径（自动补扩展名）");
            cfg.add(outFileField, c);
            c.gridx=3; c.weightx=0;
            JButton outBtn = fileBtn("浏览...");
            outBtn.addActionListener(e -> chooseFile(outFileField, true));
            cfg.add(outBtn, c);

            // 输出格式 —— [FIX-11] 修复显示不全，强制设置最小宽度并允许水平拉伸
            c.gridy=3; c.gridx=0; c.weightx=0;
            cfg.add(ctrlLabel("输出格式:"), c);
            c.gridx=1; c.weightx=0.5; c.fill = GridBagConstraints.HORIZONTAL;  // 允许水平填充
            outFmtBox = new JComboBox<>(new String[]{"TXT (空格分隔)","CSV (逗号分隔)","JSON 数组","Excel (.xlsx)"});
            outFmtBox.setFont(cnFont(Font.PLAIN, 14));
            outFmtBox.setBackground(new Color(28,33,52));
            outFmtBox.setForeground(TEXT_PRI);
            // 强制设置一个较长的原型显示字符串，保证下拉框有足够宽度
            outFmtBox.setPrototypeDisplayValue("XXXXXXXXXX");
            outFmtBox.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
                @Override protected JButton createArrowButton() {
                    JButton btn = new JButton() {
                        @Override protected void paintComponent(Graphics g) {
                            Graphics2D g2 = aa(g);
                            g2.setColor(new Color(40,46,72)); g2.fillRect(0,0,getWidth(),getHeight());
                            g2.setColor(ACCENT_INDIGO);
                            int cx = getWidth()/2, cy = getHeight()/2;
                            Polygon p = new Polygon();
                            p.addPoint(cx - 4, cy - 2);
                            p.addPoint(cx + 4, cy - 2);
                            p.addPoint(cx, cy + 3);
                            g2.fillPolygon(p);
                        }
                    };
                    btn.setBorder(BorderFactory.createMatteBorder(0,1,0,0,new Color(50,55,80)));
                    btn.setContentAreaFilled(false); btn.setFocusPainted(false);
                    return btn;
                }
                @Override public void paintCurrentValueBackground(Graphics g,Rectangle b,boolean hasFocus){
                    Graphics2D g2=aa(g);
                    g2.setColor(new Color(28,33,52)); g2.fillRect(b.x,b.y,b.width,b.height);
                }
            });
            outFmtBox.setRenderer(new DefaultListCellRenderer() {
                @Override public Component getListCellRendererComponent(
                        JList<?> list, Object value, int index, boolean isSelected, boolean hasFocus) {
                    JLabel lbl = new JLabel(value == null ? "" : value.toString()) {
                        @Override protected void paintComponent(Graphics g) {
                            Graphics2D g2 = aa(g);
                            if (isSelected) {
                                g2.setPaint(new GradientPaint(0,0,ACCENT_INDIGO,getWidth(),0,ACCENT_VIOLET));
                            } else {
                                g2.setColor(index == -1 ? new Color(28,33,52) : new Color(22,26,40));
                            }
                            g2.fillRect(0,0,getWidth(),getHeight());
                            g2.setFont(getFont()); g2.setColor(getForeground());
                            String txt = getText();
                            int avail = getWidth() - 24;
                            FontMetrics fmC = g2.getFontMetrics();
                            while (fmC.stringWidth(txt) > avail && txt.length() > 1)
                                txt = txt.substring(0, txt.length()-1);
                            if (!txt.equals(getText())) txt = txt.substring(0,txt.length()-1) + "…";
                            g2.drawString(txt, 12, (getHeight()+fmC.getAscent()-fmC.getDescent())/2);
                        }
                    };
                    lbl.setFont(cnFont(Font.PLAIN, 14));
                    lbl.setForeground(isSelected ? Color.WHITE : TEXT_PRI);
                    lbl.setOpaque(false);
                    lbl.setPreferredSize(new Dimension(lbl.getPreferredSize().width, 38));
                    lbl.setBorder(BorderFactory.createEmptyBorder(0,12,0,8));
                    return lbl;
                }
            });
            outFmtBox.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(50,55,80)),
                    BorderFactory.createEmptyBorder(2,0,2,0)));
            cfg.add(outFmtBox, c);

            bg.add(cfg, BorderLayout.NORTH);

            // ── 终端日志 ───────────────────────────────────────────────────
            logConsole = new JTextArea();
            logConsole.setBackground(new Color(8, 10, 14));
            logConsole.setForeground(new Color(16,185,129));
            logConsole.setFont(cnFont(Font.PLAIN, 14));
            logConsole.setEditable(false);
            // [FIX-10] 启用自动换行，避免长行导致显示不完整
            logConsole.setLineWrap(true);
            logConsole.setWrapStyleWord(true);
            logConsole.setMargin(new Insets(12,14,12,14));
            logConsole.append("╔══════════════════════════════════════════════════════╗\n");
            logConsole.append("║  企业级排序引擎 v3.0  — 支持百万级数据跑批          ║\n");
            logConsole.append("║  [FIX] 支持带 # 注释的导出文件重新导入             ║\n");
            logConsole.append("║  [FIX] 支持 JSON / CSV / TXT / DAT 多格式          ║\n");
            logConsole.append("╚══════════════════════════════════════════════════════╝\n");
            logConsole.append(">> SYSTEM READY.  选择算法与文件后点击「开始执行数据跑批」\n");

            JScrollPane scroll = new JScrollPane(logConsole);
            scroll.setBorder(BorderFactory.createLineBorder(new Color(30,36,56)));
            bg.add(scroll, BorderLayout.CENTER);

            // ── 进度条 + 按钮 ──────────────────────────────────────────────
            JPanel bottom = new JPanel(new BorderLayout(12,0));
            bottom.setOpaque(false);

            progressBar = new JProgressBar(0,100);
            progressBar.setStringPainted(true);
            progressBar.setFont(cnFont(Font.BOLD, 14));
            progressBar.setPreferredSize(new Dimension(0, 34));
            progressBar.setBackground(new Color(20,24,38));
            progressBar.setForeground(ACCENT_INDIGO);
            progressBar.setString("就绪");
            bottom.add(progressBar, BorderLayout.CENTER);

            // 按钮组
            JPanel btnGroup = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            btnGroup.setOpaque(false);

            cancelBtn = actionBtn("中止", new Color(100,116,139));
            cancelBtn.setEnabled(false);
            cancelBtn.addActionListener(e -> {
                cancelFlag.set(true);
                if (currentWorker != null) currentWorker.cancel(true);
                log("[用户] 正在中止任务...");
                cancelBtn.setEnabled(false);
            });
            btnGroup.add(cancelBtn);

            startExecBtn = actionBtn("开始执行数据跑批", ACCENT_RED);
            startExecBtn.setPreferredSize(new Dimension(220,42));
            startExecBtn.addActionListener(e -> executeBigDataSort());
            btnGroup.add(startExecBtn);

            bottom.add(btnGroup, BorderLayout.EAST);
            bg.add(bottom, BorderLayout.SOUTH);
        }

        public void updateAlgorithmLabel() {
            algoNameLabel.setText(currentSortType.isEmpty() ? "请先在上方菜单选择算法" : "▪  " + currentSortType);
        }

        private void log(String msg) {
            SwingUtilities.invokeLater(() -> {
                String ts = new SimpleDateFormat("HH:mm:ss.SSS").format(new Date());
                logConsole.append("[" + ts + "]  " + msg + "\n");
                logConsole.setCaretPosition(logConsole.getDocument().getLength());
            });
        }

        private void setProgress(int val, String text) {
            SwingUtilities.invokeLater(() -> {
                progressBar.setValue(val);
                progressBar.setString(text);
            });
        }

        private void chooseFile(JTextField target, boolean isSave) {
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle(isSave ? "选择保存位置" : "选择源数据文件");
            fc.setFileFilter(new FileNameExtensionFilter(
                    "数据文件 (txt, csv, dat, json, xlsx)", "txt","csv","dat","json","xlsx"));
            if (isSave) fc.setSelectedFile(new File("sorted_result.txt"));
            int res = isSave ? fc.showSaveDialog(this) : fc.showOpenDialog(this);
            if (res == JFileChooser.APPROVE_OPTION) {
                File f = fc.getSelectedFile();
                if (isSave && !f.getName().contains(".")) f = new File(f.getAbsolutePath() + ".txt");
                target.setText(f.getAbsolutePath()); target.repaint();
            }
        }

        // ── [FIX-07] 执行前完整校验 ──────────────────────────────────────
        private boolean validateInputs() {
            if (currentSortType.isEmpty()) { warn("未分配算法引擎！请先选择排序算法。"); return false; }
            String ip = inFileField.getText().trim();
            String op = outFileField.getText().trim();
            if (ip.isEmpty()) { warn("请选择源数据文件！"); return false; }
            if (op.isEmpty()) { warn("请选择排序输出文件路径！"); return false; }
            File inf = new File(ip);
            if (!inf.exists())  { warn("源文件不存在：\n" + ip); return false; }
            if (!inf.canRead()) { warn("源文件无读取权限：\n" + ip); return false; }
            File outDir = new File(op).getParentFile();
            if (outDir != null && !outDir.exists()) {
                boolean ok = darkConfirm(this, "目录确认",
                        "输出目录不存在，是否自动创建？\n" + outDir.getAbsolutePath(), 1);
                if (ok) outDir.mkdirs(); else return false;
            }
            long fileBytes = inf.length();
            long estimatedInts = fileBytes / 4;
            long estimatedMB   = (estimatedInts * 4) / (1024*1024);
            if (estimatedMB > 500) {
                boolean ok = darkConfirm(this, "大数据内存预警",
                        "预估数据量约 " + new DecimalFormat("#,###").format(estimatedInts) + " 条\n" +
                                "int[] 约占用 " + estimatedMB + " MB 内存\n" +
                                "继续执行？（建议 JVM 启动参数添加 -Xmx2g）", 2);
                if (!ok) return false;
            }
            return true;
        }

        // ── 主执行方法 ────────────────────────────────────────────────────
        private void executeBigDataSort() {
            if (!validateInputs()) return;

            final String inPath  = inFileField.getText().trim();
            final int    fmt     = outFmtBox.getSelectedIndex();
            final String outPath = autoSuffix(outFileField.getText().trim(), fmt);
            final String algo    = currentSortType;
            final String stability = getStability(algo);   // [FIX-12] 获取稳定性

            cancelFlag.set(false);
            startExecBtn.setEnabled(false);
            cancelBtn.setEnabled(true);
            progressBar.setForeground(ACCENT_INDIGO);
            log("═══════════════════════════════════════════");
            log(">> 任务启动  算法: " + algo + "  稳定性: " + stability);
            log(">> 源文件: " + inPath);
            log(">> 目标文件: " + outPath + "  格式: " + outFmtBox.getSelectedItem());

            currentWorker = new SwingWorker<Void, Object>() {
                long   t0;
                int[]  data;
                int    skipped   = 0;
                long   sortMs;

                @Override
                protected Void doInBackground() throws Exception {
                    t0 = System.currentTimeMillis();

                    publish("P:5"); publish("L:[阶段 1/3] 扫描文件，准备读取...");
                    data = readDataFile(inPath);
                    if (isCancelled() || cancelFlag.get()) { publish("L:[中止] 已取消。"); return null; }
                    publish("L:>> 有效记录: " + fmt(data.length) + " 条   跳过无效 token: " + fmt(skipped) + " 个");
                    if (data.length == 0) {
                        throw new IOException("源文件中没有可排序的有效整数");
                    }
                    publish("L:>> 读取耗时: " + (System.currentTimeMillis()-t0) + " ms");
                    publish("P:25");

                    if (data.length > 200_000 && (algo.equals("直接插入排序") || algo.equals("折半插入排序") || algo.equals("冒泡排序") || algo.equals("直接选择排序"))) {
                        final boolean[] choice = {false};
                        SwingUtilities.invokeAndWait(() -> {
                            choice[0] = darkConfirm(ProcessPanel.this, "大数据性能预警",
                                    "当前数据量: " + fmt(data.length) + " 条\n" +
                                            algo + " 时间复杂度为 O(n²)，预计耗时极长\n\n" +
                                            "点击「是(Y)」自动切换为希尔排序 O(n·logn)\n" +
                                            "点击「否(N)」继续使用当前算法（可能耗时数分钟）", 2);
                        });
                        if (choice[0]) {
                            publish("L:!! 自动切换为希尔排序以保证性能");
                            pureShellSort(data, this);
                        } else {
                            publish("L:!! 继续使用 " + algo + "（请耐心等待）");
                            runAlgo(data);
                        }
                    } else {
                        runAlgo(data);
                    }

                    if (isCancelled() || cancelFlag.get()) { publish("L:[中止] 排序已取消。"); return null; }
                    publish("P:82");

                    publish("L:[阶段 3/3] 写入磁盘 (格式: " + outFmtBox.getSelectedItem() + ")...");
                    writeDataFile(outPath, data, fmt);
                    publish("P:100");

                    long total = System.currentTimeMillis() - t0;
                    int  min   = data[0], max = data[data.length-1];
                    long median= data[data.length/2];
                    publish("L:─────────────────────── 任务报告 ───────────────────────");
                    publish("L:  有效记录    : " + fmt(data.length) + " 条");
                    publish("L:  排序算法    : " + algo);
                    publish("L:  稳定性      : " + stability);   // [FIX-12] 输出稳定性
                    publish("L:  时间复杂度  : " + getComplexity(algo));
                    publish("L:  最小值      : " + min);
                    publish("L:  最大值      : " + max);
                    publish("L:  中位数(近似): " + median);
                    publish("L:  排序CPU耗时 : " + sortMs + " ms");
                    publish("L:  全流程耗时  : " + total + " ms");
                    publish("L:  输出文件    : " + outPath);
                    publish("L:────────────────────────────────────────────────────────");
                    return null;
                }

                private int[] readDataFile(String path) throws IOException {
                    String pLow = path.toLowerCase();
                    if (pLow.endsWith(".xls") && !pLow.endsWith(".xlsx")) {
                        throw new IOException(
                                "暂不支持 Excel 97-2003 (.xls) 格式\n" +
                                        "请在 Excel 中「另存为」→ 选择 .xlsx 格式后重试");
                    }
                    if (pLow.endsWith(".xlsx")) {
                        try { return readXlsxData(path); }
                        catch (IOException ex) { throw ex; }
                        catch (Exception ex) {
                            throw new IOException("Excel 解析失败: " + ex.getMessage(), ex);
                        }
                    }
                    publish("L:   正在预扫行数...");
                    long lineCount = 0;
                    try (BufferedReader br = new BufferedReader(new FileReader(path), 1<<16)) {
                        while (br.readLine() != null) lineCount++;
                    }
                    int   cap  = (int) Math.min(lineCount * 8, Integer.MAX_VALUE / 2);
                    int[] buf  = new int[cap];
                    int   cnt  = 0;

                    try (BufferedReader br = new BufferedReader(new FileReader(path), 1<<16)) {
                        String line;
                        long lno = 0;
                        while ((line = br.readLine()) != null) {
                            lno++;
                            if (isCancelled() || cancelFlag.get()) break;

                            String trimmed = line.trim();
                            if (trimmed.isEmpty()) continue;
                            if (trimmed.startsWith("#"))  continue;
                            if (trimmed.startsWith("//")) continue;
                            if (trimmed.startsWith("/*")) continue;
                            if (trimmed.startsWith("*"))  continue;

                            trimmed = trimmed.replaceAll("[\\[\\]{}\"'`]", " ");
                            String[] parts = trimmed.split("[,\\s;:\\t]+");
                            for (String p : parts) {
                                p = p.trim();
                                if (p.isEmpty()) continue;
                                try {
                                    if (p.contains(".")) p = p.substring(0, p.indexOf('.'));
                                    int v = Integer.parseInt(p);
                                    if (cnt >= buf.length) buf = Arrays.copyOf(buf, buf.length * 2);
                                    buf[cnt++] = v;
                                } catch (NumberFormatException ignore) {
                                    skipped++;
                                }
                            }
                            if (lno % 50000 == 0) {
                                int pct = (int)(5 + (lno * 20.0 / lineCount));
                                publish("P:" + pct);
                                publish("L:   已读取 " + fmt(lno) + " / " + fmt(lineCount) + " 行...");
                            }
                        }
                    }
                    return Arrays.copyOf(buf, cnt);
                }

                private void writeDataFile(String path, int[] arr, int fmt) throws IOException {
                    if (fmt == 3) {
                        try { writeXlsxData(path, arr); }
                        catch (IOException ex) { throw ex; }
                        catch (Exception ex) {
                            throw new IOException("Excel 写入失败: " + ex.getMessage(), ex);
                        }
                        return;
                    }
                    if (fmt == 1 && !path.toLowerCase().endsWith(".csv"))
                        path = path.replaceAll("\\.[^.]+$","") + ".csv";
                    if (fmt == 2 && !path.toLowerCase().endsWith(".json"))
                        path = path.replaceAll("\\.[^.]+$","") + ".json";

                    try (BufferedWriter bw = new BufferedWriter(new FileWriter(path), 1<<16)) {
                        if (fmt == 2) {
                            bw.write("[\n  ");
                            for (int i=0; i<arr.length; i++) {
                                bw.write(String.valueOf(arr[i]));
                                if (i < arr.length-1) {
                                    bw.write(i % 20 == 19 ? ",\n  " : ", ");
                                }
                                if (i % 100000 == 99999) {
                                    publish("P:" + (82 + (int)(i * 15.0 / arr.length)));
                                }
                            }
                            bw.write("\n]");
                        } else {
                            char sep = fmt == 1 ? ',' : ' ';
                            if (fmt == 1) {
                                bw.write("# SortVisualizer Export  algorithm=" + algo + "  count=" + arr.length + "\n");
                            } else {
                                bw.write("# SortVisualizer Export  algorithm=" + algo + "  count=" + arr.length + "\n");
                            }
                            StringBuilder sb = new StringBuilder(4096);
                            for (int i=0; i<arr.length; i++) {
                                sb.append(arr[i]);
                                if (i < arr.length-1) {
                                    if (fmt == 1) sb.append(sep);
                                    else sb.append(i % 20 == 19 ? '\n' : sep);
                                }
                                if (sb.length() > 65536) { bw.write(sb.toString()); sb.setLength(0); }
                                if (i % 200000 == 199999) publish("P:" + (82 + (int)(i*15.0/arr.length)));
                            }
                            if (sb.length() > 0) bw.write(sb.toString());
                            bw.write('\n');
                        }
                    }
                }

                private void runAlgo(int[] arr) {
                    publish("L:[阶段 2/3] 排序引擎全速运转...");
                    long s = System.currentTimeMillis();
                    switch (algo) {
                        case "直接插入排序": pureDirectInsert(arr, this);              break;
                        case "折半插入排序": pureBinaryInsert(arr, this);              break;
                        case "希尔排序":     pureShellSort(arr, this);                break;
                        case "冒泡排序":     pureBubbleSort(arr, this);               break;
                        case "快速排序":     pureQuickSort(arr, 0, arr.length-1, this); break;
                        case "直接选择排序": pureDirectSelect(arr, this);             break;
                        case "堆排序":       pureHeapSort(arr, this);                  break;
                        case "归并排序":     pureMergeSort(arr, this);                 break;
                        case "基数排序":     pureRadixSort(arr, this);                 break;
                        default:             Arrays.sort(arr);
                    }
                    sortMs = System.currentTimeMillis() - s;
                    publish("L:>> 排序完成  CPU 耗时: " + sortMs + " ms");
                }

                @Override
                protected void process(List<Object> chunks) {
                    for (Object o : chunks) {
                        String s = (String) o;
                        if (s.startsWith("P:")) {
                            try { progressBar.setValue(Integer.parseInt(s.substring(2))); } catch (Exception ignore) {}
                            progressBar.setString(progressBar.getValue() + "%");
                        } else if (s.startsWith("L:")) {
                            String ts = new SimpleDateFormat("HH:mm:ss.SSS").format(new Date());
                            logConsole.append("[" + ts + "]  " + s.substring(2) + "\n");
                            logConsole.setCaretPosition(logConsole.getDocument().getLength());
                        }
                    }
                }

                @Override
                protected void done() {
                    startExecBtn.setEnabled(true);
                    cancelBtn.setEnabled(false);
                    try {
                        get();
                        if (!cancelFlag.get()) {
                            progressBar.setForeground(ACCENT_GREEN);
                            progressBar.setString("完成");
                            updateStatus("跑批完成！", ACCENT_GREEN);
                        } else {
                            progressBar.setForeground(ACCENT_AMBER);
                            progressBar.setString("已中止");
                            updateStatus("任务已中止", ACCENT_AMBER);
                        }
                    } catch (Exception ex) {
                        progressBar.setForeground(ACCENT_RED);
                        progressBar.setString("失败");
                        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                        log("[严重错误] " + cause.getClass().getSimpleName() + ": " + cause.getMessage());
                        updateStatus("执行失败！", ACCENT_RED);
                    }
                }

                private int[] readXlsxData(String path) throws Exception {
                    publish("L:[Excel] 使用内置 ZIP/XML 引擎解析 .xlsx...");
                    publish("P:6");
                    ZipFile zip = new ZipFile(path);
                    ZipEntry sheet = null;
                    Enumeration<? extends ZipEntry> en = zip.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (e.getName().startsWith("xl/worksheets/") && e.getName().endsWith(".xml")) {
                            sheet = e; break;
                        }
                    }
                    if (sheet == null) { zip.close(); throw new IOException("文件中未找到工作表"); }
                    publish("L:[Excel]   工作表: " + sheet.getName() + "  开始流式解析...");
                    ExcelSheetHandler handler = new ExcelSheetHandler();
                    SAXParserFactory spf = SAXParserFactory.newInstance();
                    spf.setNamespaceAware(false);
                    spf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                    spf.newSAXParser().parse(zip.getInputStream(sheet), handler);
                    zip.close();
                    int[] result = handler.getResult();
                    skipped = handler.getSkipped();
                    publish("P:25");
                    publish("L:[Excel]   解析完成 → 提取 " + fmt(result.length) +
                            " 个整数，跳过非数值单元格 " + fmt(skipped) + " 个");
                    return result;
                }

                private void writeXlsxData(String path, int[] arr) throws Exception {
                    if (!path.toLowerCase().endsWith(".xlsx"))
                        path = path.replaceAll("\\.[^.]+$", "") + ".xlsx";
                    try (ZipOutputStream zos = new ZipOutputStream(
                            new java.io.BufferedOutputStream(new FileOutputStream(path), 1 << 16))) {
                        zos.setLevel(Deflater.BEST_SPEED);
                        putXmlEntry(zos, "[Content_Types].xml",
                                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                                        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                                        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                                        "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                                        "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
                                        "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                                        "</Types>");
                        putXmlEntry(zos, "_rels/.rels",
                                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                                        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                                        "</Relationships>");
                        putXmlEntry(zos, "xl/_rels/workbook.xml.rels",
                                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                                        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
                                        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
                                        "</Relationships>");
                        putXmlEntry(zos, "xl/workbook.xml",
                                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                        "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                                        "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                                        "<sheets><sheet name=\"SortedData\" sheetId=\"1\" r:id=\"rId1\"/></sheets>" +
                                        "</workbook>");
                        putXmlEntry(zos, "xl/styles.xml",
                                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                        "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                                        "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
                                        "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill>" +
                                        "<fill><patternFill patternType=\"gray125\"/></fill></fills>" +
                                        "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
                                        "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                                        "<cellXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/></cellXfs>" +
                                        "</styleSheet>");
                        zos.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
                        writeSheetXml(zos, arr);
                        zos.closeEntry();
                    }
                }

                private void putXmlEntry(ZipOutputStream zos, String name, String xml) throws IOException {
                    zos.putNextEntry(new ZipEntry(name));
                    zos.write(xml.getBytes("UTF-8"));
                    zos.closeEntry();
                }

                private void writeSheetXml(java.io.OutputStream out, int[] arr) throws IOException {
                    java.io.BufferedWriter bw = new java.io.BufferedWriter(
                            new java.io.OutputStreamWriter(out, "UTF-8"), 1 << 16);
                    bw.write("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
                    bw.write("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
                    bw.write("<sheetData>");
                    bw.write("<row r=\"1\">" +
                            "<c r=\"A1\" t=\"inlineStr\"><is><t>SortVisualizer Export</t></is></c>" +
                            "<c r=\"B1\" t=\"inlineStr\"><is><t>Algorithm: " + algo + "</t></is></c>" +
                            "<c r=\"C1\" t=\"inlineStr\"><is><t>Count: " + arr.length + "</t></is></c>" +
                            "</row>");
                    bw.write("<row r=\"2\">" +
                            "<c r=\"A2\" t=\"inlineStr\"><is><t>Index</t></is></c>" +
                            "<c r=\"B2\" t=\"inlineStr\"><is><t>Value</t></is></c>" +
                            "</row>");
                    StringBuilder sb = new StringBuilder(1 << 16);
                    for (int i = 0; i < arr.length; i++) {
                        int row = i + 3;
                        sb.append("<row r=\"").append(row).append("\">");
                        sb.append("<c r=\"A").append(row).append("\"><v>").append(i + 1).append("</v></c>");
                        sb.append("<c r=\"B").append(row).append("\"><v>").append(arr[i]).append("</v></c>");
                        sb.append("</row>");
                        if (sb.length() > 1 << 16) { bw.write(sb.toString()); sb.setLength(0); }
                        if (i % 200_000 == 199_999)
                            publish("P:" + Math.min(99, 82 + (int)(i * 15.0 / arr.length)));
                    }
                    if (sb.length() > 0) bw.write(sb.toString());
                    bw.write("</sheetData></worksheet>");
                    bw.flush();
                }
            };
            currentWorker.execute();
        }

        private String autoSuffix(String path, int fmt) {
            if (!path.contains(".")) {
                switch (fmt) {
                    case 1: path += ".csv";  break;
                    case 2: path += ".json"; break;
                    case 3: path += ".xlsx"; break;
                    default: path += ".txt";
                }
            }
            return path;
        }
        private String fmt(long n) { return new DecimalFormat("#,###").format(n); }
    }

    // ════════════════════════════════════════════════════════════════════════
    //  高性能纯净版排序算法  (带进度汇报，支持取消)
    // ════════════════════════════════════════════════════════════════════════

    private void pureDirectInsert(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        for (int i = 1; i < n; i++) {
            if (w != null && w.isCancelled()) return;
            int key = arr[i], j = i-1;
            while (j >= 0 && arr[j] > key) { arr[j+1] = arr[j]; j--; }
            arr[j+1] = key;
            if (i % (n/100 + 1) == 0 && w != null)
                w.firePropertyChange("progress", 25, 25 + (int)(i * 57.0 / n));
        }
    }

    private void pureBinaryInsert(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        for (int i = 1; i < n; i++) {
            if (w != null && w.isCancelled()) return;
            int key = arr[i], lo = 0, hi = i-1;
            while (lo <= hi) {
                int mid = (lo+hi) >>> 1;
                if (arr[mid] <= key) lo = mid+1; else hi = mid-1;
            }
            System.arraycopy(arr, lo, arr, lo+1, i-lo);
            arr[lo] = key;
            if (i % (n/100 + 1) == 0 && w != null)
                w.firePropertyChange("progress", 25, 25 + (int)(i * 57.0 / n));
        }
    }

    private void pureShellSort(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length, h = 1;
        while (h < n/3) h = h*3+1;
        int pass = 0, totalPass = 0;
        for (int t=h; t>=1; t/=3) totalPass++;
        while (h >= 1) {
            if (w != null && w.isCancelled()) return;
            for (int i = h; i < n; i++) {
                int key = arr[i], j = i;
                while (j >= h && arr[j-h] > key) { arr[j] = arr[j-h]; j -= h; }
                arr[j] = key;
            }
            pass++;
            if (w != null) w.firePropertyChange("progress", 25, 25 + (int)(pass * 57.0 / (totalPass+1)));
            h /= 3;
        }
    }

    private void pureBubbleSort(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        for (int i = 0; i < n - 1; i++) {
            if (w != null && w.isCancelled()) return;
            boolean swapped = false;
            for (int j = 0; j < n - 1 - i; j++) {
                if (arr[j] > arr[j + 1]) {
                    int tmp = arr[j]; arr[j] = arr[j + 1]; arr[j + 1] = tmp;
                    swapped = true;
                }
            }
            if (!swapped) break;
            if (w != null && i % Math.max(1, n / 100) == 0)
                w.firePropertyChange("progress", 25, 25 + (int)(i * 57.0 / n));
        }
    }

    private void pureQuickSort(int[] arr, int lo, int hi, SwingWorker<?,Object> w) {
        java.util.Deque<int[]> stack = new java.util.ArrayDeque<>();
        stack.push(new int[]{lo, hi});
        int n = hi - lo + 1;
        while (!stack.isEmpty()) {
            if (w != null && w.isCancelled()) return;
            int[] range = stack.pop();
            int l = range[0], h = range[1];
            if (l >= h) continue;

            int mid = l + (h - l) / 2;
            if (arr[l] > arr[mid]) { int t = arr[l]; arr[l] = arr[mid]; arr[mid] = t; }
            if (arr[l] > arr[h])   { int t = arr[l]; arr[l] = arr[h];   arr[h]   = t; }
            if (arr[mid] > arr[h]) { int t = arr[mid]; arr[mid] = arr[h]; arr[h] = t; }
            int pivot = arr[mid];
            int t = arr[mid]; arr[mid] = arr[h - 1]; arr[h - 1] = t;

            int i = l, j = h - 1;
            while (true) {
                while (arr[++i] < pivot) {}
                while (arr[--j] > pivot) {}
                if (i >= j) break;
                t = arr[i]; arr[i] = arr[j]; arr[j] = t;
            }
            t = arr[i]; arr[i] = arr[h - 1]; arr[h - 1] = t;

            stack.push(new int[]{l,     i - 1});
            stack.push(new int[]{i + 1, h    });
            if (w != null)
                w.firePropertyChange("progress", 25, 25 + (int)((double)(n - stack.size()) / n * 57));
        }
    }

    private void pureDirectSelect(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        for (int i = 0; i < n - 1; i++) {
            if (w != null && w.isCancelled()) return;
            int minIdx = i;
            for (int j = i + 1; j < n; j++) {
                if (arr[j] < arr[minIdx]) minIdx = j;
            }
            if (minIdx != i) { int tmp = arr[i]; arr[i] = arr[minIdx]; arr[minIdx] = tmp; }
            if (w != null && i % Math.max(1, n / 100) == 0)
                w.firePropertyChange("progress", 25, 25 + (int)(i * 57.0 / n));
        }
    }

    private void pureHeapSort(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        for (int i = n / 2 - 1; i >= 0; i--) {
            if (w != null && w.isCancelled()) return;
            siftDown(arr, i, n);
        }
        for (int i = n - 1; i > 0; i--) {
            if (w != null && w.isCancelled()) return;
            int tmp = arr[0]; arr[0] = arr[i]; arr[i] = tmp;
            siftDown(arr, 0, i);
            if (w != null && i % Math.max(1, n / 100) == 0)
                w.firePropertyChange("progress", 25, 25 + (int)((n - i) * 57.0 / n));
        }
    }

    private void siftDown(int[] arr, int root, int size) {
        int val = arr[root];
        while (root < size / 2) {
            int child = root * 2 + 1;
            if (child + 1 < size && arr[child + 1] > arr[child]) child++;
            if (val >= arr[child]) break;
            arr[root] = arr[child];
            root = child;
        }
        arr[root] = val;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  演示模式录制版 — 交换排序（每步 snap 一帧）
    // ════════════════════════════════════════════════════════════════════════

    private void visBubbleSort(int[] arr) {
        int n = arr.length;
        int[] c = new int[n];
        snap(arr, c, "初始序列");
        for (int i = 0; i < n - 1; i++) {
            boolean swapped = false;
            snap(arr, c, "第"+(i+1)+"趟冒泡：在未排序区[0.."+(n-1-i)+"]中，相邻元素两两比较，大者后移");
            for (int j = 0; j < n - 1 - i; j++) {
                Arrays.fill(c, 0);
                for (int k = n - i; k < n; k++) c[k] = 2;
                c[j] = 1; c[j + 1] = 3;
                snap(arr, c, "比较 arr["+j+"]="+arr[j]+" 与 arr["+(j+1)+"]="+arr[j+1]+(arr[j]>arr[j+1]?" > ，交换":" <= ，不交换"));
                if (arr[j] > arr[j + 1]) {
                    int tmp = arr[j]; arr[j] = arr[j + 1]; arr[j + 1] = tmp;
                    swapped = true;
                    Arrays.fill(c, 0);
                    for (int k = n - i; k < n; k++) c[k] = 2;
                    c[j] = 3; c[j + 1] = 1;
                    snap(arr, c, "交换后：arr["+j+"]="+arr[j]+"，arr["+(j+1)+"]="+arr[j+1]);
                }
            }
            Arrays.fill(c, 0);
            for (int k = n - 1 - i; k < n; k++) c[k] = 2;
            snap(arr, c, "第"+(i+1)+"趟结束：arr["+(n-1-i)+"]="+(arr[n-1-i])+" 已沉底，归位");
            if (!swapped) { snap(arr, c, "本趟无交换，序列已有序，提前终止"); break; }
        }
        Arrays.fill(c, 2); snap(arr, c, "冒泡排序完成");
    }

    private void visQuickSort(int[] arr) {
        int[] c = new int[arr.length];
        snap(arr, c, "初始序列，快速排序：每趟以基准(pivot)将序列分为两个子序列");
        visQSHelper(arr, c, 0, arr.length - 1);
        Arrays.fill(c, 2); snap(arr, c, "快速排序完成");
    }

    private void visQSHelper(int[] arr, int[] c, int lo, int hi) {
        if (lo >= hi) {
            if (lo == hi) { c[lo] = 2; snap(arr, c, "arr["+lo+"]="+arr[lo]+" 单元素，已就位"); }
            return;
        }
        int mid = lo + (hi - lo) / 2;
        if (arr[lo] > arr[mid]) { int t = arr[lo]; arr[lo] = arr[mid]; arr[mid] = t; }
        if (arr[lo] > arr[hi])  { int t = arr[lo]; arr[lo] = arr[hi];  arr[hi]  = t; }
        if (arr[mid] > arr[hi]) { int t = arr[mid]; arr[mid] = arr[hi]; arr[hi] = t; }
        int pivot = arr[hi];

        Arrays.fill(c, 0);
        for (int k = lo; k <= hi; k++) c[k] = 1;
        c[hi] = 3;
        snap(arr, c, "子序列["+lo+".."+hi+"]，选取基准 pivot="+pivot+"（末位），i=j 双指针从两端向中间扫描");

        int p = lo - 1;
        for (int j = lo; j < hi; j++) {
            if (arr[j] <= pivot) {
                p++;
                snap(arr, c, "arr["+j+"]="+arr[j]+" <= pivot="+pivot+"，与小区边界 arr["+p+"] 交换");
                int t = arr[p]; arr[p] = arr[j]; arr[j] = t;
                Arrays.fill(c, 0);
                for (int k = lo; k <= hi; k++) c[k] = 1;
                c[hi] = 3; c[p] = 2;
                snap(arr, c, "交换后，arr["+p+"]="+arr[p]+" 进入小于等于pivot区["+lo+".."+p+"]");
            }
        }
        int pivotIdx = p + 1;
        int t = arr[pivotIdx]; arr[pivotIdx] = arr[hi]; arr[hi] = t;
        Arrays.fill(c, 0);
        for (int k = lo; k <= hi; k++) c[k] = 1;
        c[pivotIdx] = 3;
        snap(arr, c, "pivot="+pivot+" 就位于 arr["+pivotIdx+"]，左区["+lo+".."+(pivotIdx-1)+"] 右区["+(pivotIdx+1)+".."+hi+"]");

        visQSHelper(arr, c, lo,          pivotIdx - 1);
        visQSHelper(arr, c, pivotIdx + 1, hi          );

        for (int k = lo; k <= hi; k++) c[k] = 2;
        snap(arr, c, "子序列["+lo+".."+hi+"] 排序完成");
    }

    // ════════════════════════════════════════════════════════════════════════
    //  演示模式录制版 — 选择排序
    // ════════════════════════════════════════════════════════════════════════

    private void visDirectSelect(int[] arr) {
        int n = arr.length;
        int[] c = new int[n];
        snap(arr, c, "初始序列");
        for (int i = 0; i < n - 1; i++) {
            int minIdx = i;
            Arrays.fill(c, 0);
            for (int k = 0; k < i; k++) c[k] = 2;
            c[i] = 3;
            snap(arr, c, "第"+(i+1)+"趟：在未排序区["+i+".."+(n-1)+"]中找最小值，当前最小 minIndex="+i+"，arr["+i+"]="+arr[i]);

            for (int j = i + 1; j < n; j++) {
                Arrays.fill(c, 0);
                for (int k = 0; k < i;      k++) c[k]      = 2;
                c[minIdx] = 3; c[j] = 1;
                snap(arr, c, "比较 arr["+j+"]="+arr[j]+" 与当前最小 arr["+minIdx+"]="+arr[minIdx]+(arr[j]<arr[minIdx]?" → 更新 minIndex="+j:""));
                if (arr[j] < arr[minIdx]) {
                    minIdx = j;
                    Arrays.fill(c, 0);
                    for (int k = 0; k < i; k++) c[k] = 2;
                    c[minIdx] = 3;
                    snap(arr, c, "更新最小值：minIndex="+minIdx+"，arr["+minIdx+"]="+arr[minIdx]);
                }
            }
            if (minIdx != i) {
                Arrays.fill(c, 0);
                for (int k = 0; k < i; k++) c[k] = 2;
                c[i] = 1; c[minIdx] = 3;
                snap(arr, c, "第"+(i+1)+"趟：最小值 arr["+minIdx+"]="+arr[minIdx]+"，与 arr["+i+"]="+arr[i]+" 交换");
                int tmp = arr[i]; arr[i] = arr[minIdx]; arr[minIdx] = tmp;
                Arrays.fill(c, 0);
                for (int k = 0; k <= i; k++) c[k] = 2;
                snap(arr, c, "第"+(i+1)+"趟结束：arr["+i+"]="+arr[i]+" 归位，已排序区[0.."+i+"]");
            } else {
                Arrays.fill(c, 0);
                for (int k = 0; k <= i; k++) c[k] = 2;
                snap(arr, c, "第"+(i+1)+"趟：arr["+i+"]="+arr[i]+" 本就最小，无需交换，归位");
            }
        }
        Arrays.fill(c, 2); snap(arr, c, "直接选择排序完成");
    }

    private void visHeapSort(int[] arr) {
        int n = arr.length;
        int[] c = new int[n];
        snap(arr, c, "初始序列，堆排序第一阶段：建初始大根堆（从最后一个非叶节点 arr["+(n/2-1)+"] 开始调整）");

        for (int i = n / 2 - 1; i >= 0; i--) {
            snap(arr, c, "调整以 arr["+i+"]="+arr[i]+" 为根的子树，使其满足大根堆性质（父>=子）");
            visSiftDown(arr, c, i, n, false);
        }
        snap(arr, c, "大根堆建立完成，arr[0]="+arr[0]+" 是堆顶（最大值）");

        for (int i = n - 1; i > 0; i--) {
            Arrays.fill(c, 0);
            for (int k = i + 1; k < n; k++) c[k] = 2;
            c[0] = 3; c[i] = 1;
            snap(arr, c, "第"+(n-i)+"次输出：堆顶 arr[0]="+arr[0]+"（最大）与末元素 arr["+i+"]="+arr[i]+" 交换");
            int tmp = arr[0]; arr[0] = arr[i]; arr[i] = tmp;
            c[0] = 1; c[i] = 2;
            snap(arr, c, "arr["+i+"]="+arr[i]+" 归位，堆缩小为 [0.."+(i-1)+"]，重新调整堆顶");
            visSiftDown(arr, c, 0, i, true);
        }
        Arrays.fill(c, 2); snap(arr, c, "堆排序完成");
    }

    private void visSiftDown(int[] arr, int[] c, int root, int size, boolean showSorted) {
        int sortedStart = showSorted ? size : arr.length;
        while (root < size / 2) {
            int child = root * 2 + 1;
            if (child + 1 < size && arr[child + 1] > arr[child]) child++;
            Arrays.fill(c, 0);
            for (int k = sortedStart; k < arr.length; k++) c[k] = 2;
            c[root] = 1; c[child] = 3;
            snap(arr, c, "比较父节点 arr["+root+"]="+arr[root]+" 与较大子节点 arr["+child+"]="+arr[child]+(arr[root]>=arr[child]?" → 满足大根堆，停止下沉":" → 不满足，交换下沉"));
            if (arr[root] >= arr[child]) break;
            int tmp = arr[root]; arr[root] = arr[child]; arr[child] = tmp;
            Arrays.fill(c, 0);
            for (int k = sortedStart; k < arr.length; k++) c[k] = 2;
            c[root] = 3; c[child] = 1;
            snap(arr, c, "交换 arr["+root+"]="+arr[root]+" 与 arr["+child+"]="+arr[child]+"，继续向下调整");
            root = child;
        }
    }

    private void pureMergeSort(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        int[] tmp = new int[n];
        int logN = Math.max(1, (int)(Math.log(n) / Math.log(2)));
        int pass = 0;
        for (int size = 1; size < n; size <<= 1) {
            if (w != null && w.isCancelled()) return;
            for (int lo = 0; lo < n - size; lo += size << 1) {
                int mid = lo + size;
                int hi  = Math.min(lo + (size << 1), n);
                mergeBlock(arr, tmp, lo, mid, hi);
            }
            pass++;
            if (w != null)
                w.firePropertyChange("progress", 25, 25 + (int)(pass * 57.0 / logN));
        }
    }

    private void mergeBlock(int[] arr, int[] tmp, int lo, int mid, int hi) {
        System.arraycopy(arr, lo, tmp, lo, hi - lo);
        int i = lo, j = mid, k = lo;
        while (i < mid && j < hi) arr[k++] = tmp[i] <= tmp[j] ? tmp[i++] : tmp[j++];
        while (i < mid) arr[k++] = tmp[i++];
    }

    private void pureRadixSort(int[] arr, SwingWorker<?,Object> w) {
        int n = arr.length;
        if (n == 0) return;
        long minL = Long.MAX_VALUE;
        for (int v : arr) if ((long)v < minL) minL = (long)v;
        long offset = minL < 0 ? -minL : 0L;

        long[] a = new long[n];
        for (int i = 0; i < n; i++) a[i] = (long)arr[i] + offset;

        long max = 0;
        for (long v : a) if (v > max) max = v;

        long[] buf = new long[n];
        int digits = max == 0 ? 1 : (int)Math.floor(Math.log10(max)) + 1;
        int pass   = 0;
        for (long exp = 1; max / exp > 0; exp *= 10) {
            if (w != null && w.isCancelled()) {
                for (int i = 0; i < n; i++) arr[i] = (int)(a[i] - offset);
                return;
            }
            radixCountSortL(a, buf, n, exp);
            pass++;
            if (w != null)
                w.firePropertyChange("progress", 25, 25 + (int)(pass * 57.0 / digits));
        }
        for (int i = 0; i < n; i++) arr[i] = (int)(a[i] - offset);
    }

    private void radixCountSortL(long[] a, long[] buf, int n, long exp) {
        int[] cnt = new int[10];
        for (long v : a) cnt[(int)((v / exp) % 10)]++;
        for (int i = 1; i < 10; i++) cnt[i] += cnt[i - 1];
        for (int i = n - 1; i >= 0; i--) buf[--cnt[(int)((a[i] / exp) % 10)]] = a[i];
        System.arraycopy(buf, 0, a, 0, n);
    }

    private void visMergeSort(int[] arr) {
        int[] c   = new int[arr.length];
        int[] tmp = new int[arr.length];
        snap(arr, c, "初始序列，归并排序：递归将序列二分，再两两归并");
        visMergeSortRec(arr, tmp, c, 0, arr.length);
        Arrays.fill(c, 2);
        snap(arr, c, "归并排序完成");
    }

    private void visMergeSortRec(int[] arr, int[] tmp, int[] c, int lo, int hi) {
        if (hi - lo <= 1) {
            if (lo < hi) { c[lo] = 2; snap(arr, c); }
            return;
        }
        int mid = (lo + hi) / 2;
        visMergeSortRec(arr, tmp, c, lo, mid);
        visMergeSortRec(arr, tmp, c, mid, hi);
        visMergeBlock(arr, tmp, c, lo, mid, hi);
    }

    private void visMergeBlock(int[] arr, int[] tmp, int[] c, int lo, int mid, int hi) {
        for (int k = lo; k < hi; k++) c[k] = 1;
        snap(arr, c, "归并子序列 ["+lo+".."+(mid-1)+"] 与 ["+mid+".."+(hi-1)+"]（复制到辅助数组，双指针合并）");

        System.arraycopy(arr, lo, tmp, lo, hi - lo);
        int i = lo, j = mid, k = lo;

        while (i < mid && j < hi) {
            c[i] = 1; c[j] = 3;
            snap(arr, c, "比较 tmp["+i+"]="+tmp[i]+" 与 tmp["+j+"]="+tmp[j]+(tmp[i]<=tmp[j]?"，取左 "+tmp[i]+" 写入 arr["+(k)+"]":"，取右 "+tmp[j]+" 写入 arr["+(k)+"]"));
            if (tmp[i] <= tmp[j]) arr[k++] = tmp[i++];
            else                  arr[k++] = tmp[j++];
        }
        while (i < mid) { c[i] = 1; snap(arr, c, "左段剩余：tmp["+i+"]="+tmp[i]+" 写入 arr["+(k)+"]"); arr[k++] = tmp[i++]; }
        while (j < hi)  { c[j] = 3; snap(arr, c, "右段剩余：tmp["+j+"]="+tmp[j]+" 写入 arr["+(k)+"]"); arr[k++] = tmp[j++]; }

        for (int x = lo; x < hi; x++) c[x] = 2;
        snap(arr, c, "子序列 ["+lo+".."+(hi-1)+"] 归并完成，已有序");
    }

    private void visRadixSort(int[] arr) {
        int n   = arr.length;
        int[] c = new int[n];
        snap(arr, c, "初始序列，基数排序：按位（个位→十位→...）多次计数排序，稳定分配-收集");

        long minL = Long.MAX_VALUE;
        for (int v : arr) if ((long)v < minL) minL = (long)v;
        long offset = minL < 0 ? -minL : 0L;

        long[] a = new long[n];
        for (int i = 0; i < n; i++) a[i] = (long)arr[i] + offset;

        long max = 0;
        for (long v : a) if (v > max) max = v;
        if (max == 0) {
            for (int i = 0; i < n; i++) arr[i] = (int)(a[i] - offset);
            Arrays.fill(c, 2); snap(arr, c, "全部为0，排序完成"); return;
        }

        int pass = 0;
        long[] lbuf = new long[n];
        String[] expName = {"个位","十位","百位","千位","万位","十万位","百万位","千万位","亿位"};

        for (long exp = 1; max / exp > 0; exp *= 10) {
            pass++;
            boolean isLast = (max / (exp * 10) <= 0);
            String bitName = pass <= expName.length ? expName[pass-1] : pass+"位";

            Arrays.fill(c, 1);
            snap(arr, c, "第"+pass+"趟（按"+bitName+"）：统计各桶(0-9)元素个数，计算累计计数，按"+bitName+"稳定分配");

            int[] cnt = new int[10];
            for (long v : a) cnt[(int)((v / exp) % 10)]++;
            StringBuilder buckets = new StringBuilder("各桶计数: ");
            for(int d=0;d<10;d++) if(cnt[d]>0) buckets.append("桶["+d+"]="+cnt[d]+" ");
            for (int i = 1; i < 10; i++) cnt[i] += cnt[i - 1];
            for (int i = n - 1; i >= 0; i--) lbuf[--cnt[(int)((a[i] / exp) % 10)]] = a[i];
            System.arraycopy(lbuf, 0, a, 0, n);

            for (int i = 0; i < n; i++) arr[i] = (int)(a[i] - offset);

            Arrays.fill(c, 3);
            snap(arr, c, "第"+pass+"趟（"+bitName+"）分配收集后："+buckets);

            Arrays.fill(c, isLast ? 2 : 0);
            snap(arr, c, isLast ? "最高位排序完成，基数排序结束" : "第"+pass+"趟完成，继续按"+(pass<expName.length?expName[pass]:(pass+1)+"位")+"排序");
        }

        Arrays.fill(c, 2);
        snap(arr, c, "基数排序完成");
    }

    // ════════════════════════════════════════════════════════════════════════
    //  [FIX-15] 排序过程弹窗 — 动画风（逐帧播放 + 粒子轨迹）
    // ════════════════════════════════════════════════════════════════════════
    private void showProcessDialog() {
        if (currentSortType.isEmpty()) { warn("请先选择排序算法！"); return; }
        if (array == null || array.length == 0) { warn("请先输入或生成数据！"); return; }
        if (sortSteps == null || sortSteps.isEmpty()) { prepareSortSteps(); currentStep = 0; }

        // ── 收集所有有说明的关键帧 ──────────────────────────────────────────
        java.util.List<int[]>  frames  = new java.util.ArrayList<>();
        java.util.List<int[]>  fColors = new java.util.ArrayList<>();
        java.util.List<String> fMsgs   = new java.util.ArrayList<>();
        for (int i = 0; i < sortSteps.size(); i++) {
            String msg = (stepMessages != null && i < stepMessages.size()) ? stepMessages.get(i) : "";
            if (!msg.isEmpty()) {
                frames.add(sortSteps.get(i));
                fColors.add(colorSteps.get(i));
                fMsgs.add(msg);
            }
        }
        if (frames.isEmpty()) {
            for (int i = 0; i < sortSteps.size(); i++) {
                frames.add(sortSteps.get(i)); fColors.add(colorSteps.get(i));
                fMsgs.add("步骤 "+(i+1));
            }
        }
        final int TOTAL = frames.size();
        final int N     = array.length;

        // ── 动画状态 ────────────────────────────────────────────────────────
        final int[]   animFrame  = {0};
        final float[] animAlpha  = {1f};     // 消息淡入 0→1
        final float[] barCur     = new float[N];   // 当前渲染高度比例（插值）
        final float[] barVel     = new float[N];   // 弹跳速度（spring 动效）
        final float[] barAlpha   = new float[N];
        final float[] scanX      = {0f};     // 扫描光束 X 位置 (0..1)
        final float[] scanAlpha  = {0f};     // 扫描光束透明度
        final float[] flashTimer = new float[N];  // 各柱子闪光 countdown
        Arrays.fill(barAlpha, 1f); Arrays.fill(barCur, 1f);

        // 粒子：{x,y,vx,vy,life,maxLife,r,g,b,size}
        final java.util.List<float[]> particles = new java.util.ArrayList<>();
        // 波纹：{cx,cy,r,maxR,life,maxLife,r_col,g_col,b_col}
        final java.util.List<float[]> ripples   = new java.util.ArrayList<>();
        // 飞线（交换轨迹）：{x1,y1,x2,y2,life,maxLife,r,g,b}
        final java.util.List<float[]> flyLines  = new java.util.ArrayList<>();

        // 初始化 barCur 为第一帧数据
        int gMax = 1;
        for (int[] s : frames) for (int v : s) if (Math.abs(v) > gMax) gMax = Math.abs(v);
        final int GMAX = gMax;
        {
            int[] a0 = frames.get(0);
            for (int i=0;i<N;i++) barCur[i]=(float)Math.abs(a0[i])/GMAX;
        }

        // ── 弹窗 ────────────────────────────────────────────────────────────
        JDialog dlg = new JDialog(this, currentSortType + " — 动画演示", false);
        dlg.setSize(960, 600);
        dlg.setMinimumSize(new Dimension(700, 460));
        dlg.setLocationRelativeTo(this);

        // ── 根面板 ──────────────────────────────────────────────────────────
        JPanel root = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                aa(g).setColor(BG_ROOT); g.fillRect(0,0,getWidth(),getHeight());
            }
        };
        root.setOpaque(false);

        // ── 标题栏 ──────────────────────────────────────────────────────────
        JPanel hdr = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setPaint(new GradientPaint(0,0,new Color(16,12,50),getWidth(),0,BG_DEEP));
                g2.fillRect(0,0,getWidth(),getHeight());
                g2.setColor(ACCENT_INDIGO); g2.setStroke(new BasicStroke(1.5f));
                g2.drawLine(0,getHeight()-1,getWidth(),getHeight()-1);
            }
        };
        hdr.setOpaque(false); hdr.setPreferredSize(new Dimension(0,60));
        hdr.setBorder(BorderFactory.createEmptyBorder(0,24,0,24));
        JLabel ttl = new JLabel(currentSortType + "  排序动画");
        ttl.setFont(cnFont(Font.BOLD,20)); ttl.setForeground(TEXT_PRI);
        hdr.add(ttl, BorderLayout.WEST);
        AlgorithmInfo ai2 = ALGORITHM_INFO.get(currentSortType);
        JLabel iLbl = new JLabel(ai2==null?"":"复杂度: "+ai2.complexity+"   稳定: "+ai2.stability);
        iLbl.setFont(cnFont(Font.PLAIN,13)); iLbl.setForeground(ACCENT_CYAN);
        hdr.add(iLbl, BorderLayout.EAST);
        root.add(hdr, BorderLayout.NORTH);

        // ── 动画画布（增强版）───────────────────────────────────────────────────
        JPanel canvas = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                int W = getWidth(), H = getHeight();

                // ── 背景：深空渐变 + 星点 ────────────────────────────────────
                g2.setPaint(new GradientPaint(0,0,new Color(8,10,22),0,H,new Color(14,16,34)));
                g2.fillRect(0,0,W,H);
                // 静态星点（用帧号做伪随机，保持稳定）
                java.util.Random starRng = new java.util.Random(42);
                g2.setColor(new Color(255,255,255,28));
                for (int si=0; si<60; si++) {
                    int sx=(int)(starRng.nextFloat()*W), sy=(int)(starRng.nextFloat()*(H*0.55f));
                    int ss=starRng.nextInt(2)+1;
                    g2.fillOval(sx,sy,ss,ss);
                }

                // ── 网格线 ───────────────────────────────────────────────────
                g2.setStroke(new BasicStroke(1,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER,1,new float[]{3,9},0));
                for (int gi=1;gi<=4;gi++){
                    int gy=H-(int)(H*0.15f)-(int)((H*0.72f)*gi/4.0f);
                    g2.setColor(new Color(30,38,68,(gi==4?80:40)));
                    g2.drawLine(30,gy,W-30,gy);
                }
                g2.setStroke(new BasicStroke(1));

                // ── 扫描光束 ─────────────────────────────────────────────────
                if (scanAlpha[0]>0.01f) {
                    int sx2 = (int)(30 + (W-60)*scanX[0]);
                    float sa = scanAlpha[0];
                    for (int gw=16; gw>=1; gw--) {
                        g2.setColor(new Color(99,102,241,(int)(sa*(28-gw))));
                        g2.fillRect(sx2-gw,0,gw*2,H);
                    }
                    g2.setPaint(new GradientPaint(sx2-1,0,new Color(180,180,255,(int)(sa*255)),sx2+1,0,new Color(99,102,241,(int)(sa*120))));
                    g2.fillRect(sx2-1,0,2,H);
                    scanAlpha[0] *= 0.88f;
                }

                // ── 基线 ────────────────────────────────────────────────────
                int baseY = H-(int)(H*0.13f);
                g2.setPaint(new GradientPaint(30,0,ACCENT_INDIGO,W-30,0,ACCENT_VIOLET));
                g2.setStroke(new BasicStroke(1.8f));
                g2.drawLine(30,baseY,W-30,baseY);
                g2.setStroke(new BasicStroke(1));

                // ── 柱子 ─────────────────────────────────────────────────────
                int[] arr2 = frames.get(animFrame[0]);
                int[] cs   = fColors.get(animFrame[0]);
                int padL=36, padR=30;
                float totalW2 = W-padL-padR;
                float barW2 = Math.max(4, totalW2/N-3);
                float gap2  = (totalW2-barW2*N)/Math.max(N-1,1);

                for (int i=0; i<N; i++) {
                    float target = (float)Math.abs(arr2[i])/GMAX;
                    // spring 弹跳插值
                    float diff   = target - barCur[i];
                    barVel[i]   += diff * 0.30f;
                    barVel[i]   *= 0.72f;
                    barCur[i]   += barVel[i];
                    if (barCur[i] < 0) barCur[i]=0;

                    float bx = padL + i*(barW2+gap2);
                    float bh = barCur[i]*(baseY-40);
                    float by = baseY - bh;
                    int   state = (cs!=null&&i<cs.length)?cs[i]:0;

                    Color c1,c2,glow1;
                    switch(state){
                        case 1: c1=new Color(255,200,40); c2=new Color(200,110,0); glow1=new Color(255,200,40,50); break;
                        case 2: c1=new Color(52,230,160); c2=new Color(10,130,80); glow1=new Color(52,230,160,40); break;
                        case 3: c1=new Color(255,80,80);  c2=new Color(170,20,20); glow1=new Color(255,80,80,50); break;
                        default:c1=new Color(99,102,241); c2=new Color(50,55,170); glow1=new Color(99,102,241,30); break;
                    }

                    // 闪光叠加（帧切换时）
                    if (flashTimer[i]>0) {
                        float ft = flashTimer[i]/12f;
                        g2.setColor(new Color(255,255,255,(int)(ft*90)));
                        g2.fillRoundRect((int)(bx-2),(int)(by-2),(int)(barW2+4),(int)(bh+4),6,6);
                        flashTimer[i]--;
                    }

                    // 发光晕圈
                    if (state==1||state==3) {
                        for (int gl=5;gl>=1;gl--) {
                            g2.setColor(new Color(glow1.getRed(),glow1.getGreen(),glow1.getBlue(),30-gl*4));
                            g2.fillRoundRect((int)(bx-gl*2),(int)(by-gl*2),(int)(barW2+gl*4),(int)(bh+gl*4),8,8);
                        }
                    }

                    // 柱体渐变
                    GradientPaint gp2 = new GradientPaint(bx,by,c1,bx,baseY,c2);
                    g2.setPaint(gp2);
                    g2.fillRoundRect((int)bx,(int)by,(int)barW2,(int)bh+1,5,5);

                    // 顶部高光
                    g2.setPaint(new GradientPaint(bx,by,new Color(255,255,255,70),bx+barW2*0.5f,by,new Color(255,255,255,0)));
                    g2.fillRoundRect((int)bx+1,(int)by+1,Math.max(2,(int)(barW2*0.45f)),Math.min(8,(int)(bh*0.2f)),3,3);

                    // 底部反光
                    g2.setColor(new Color(c1.getRed(),c1.getGreen(),c1.getBlue(),30));
                    g2.fillRect((int)bx, baseY+1, (int)barW2, 4);

                    // 数值标签
                    if (barW2>=16) {
                        int fs2 = Math.max(9,Math.min(13,(int)(barW2/3)));
                        g2.setFont(monoFont(Font.BOLD, fs2));
                        FontMetrics fmv = g2.getFontMetrics();
                        String vs = String.valueOf(arr2[i]);
                        int vx2 = (int)(bx+(barW2-fmv.stringWidth(vs))/2);
                        int vy2 = (int)(by-5);
                        if (vy2 > 14) {
                            Color vc = state==2?new Color(52,230,160):(state==1?new Color(255,200,40):(state==3?new Color(255,120,120):new Color(160,170,220)));
                            // 文字阴影
                            g2.setColor(new Color(0,0,0,80));
                            g2.drawString(vs, vx2+1, vy2+1);
                            g2.setColor(vc);
                            g2.drawString(vs, vx2, vy2);
                        }
                    }

                    // 索引标签（底部）
                    if (barW2>=20) {
                        g2.setFont(monoFont(Font.PLAIN, 9));
                        FontMetrics fmi = g2.getFontMetrics();
                        String is2 = "["+i+"]";
                        g2.setColor(new Color(60,70,110));
                        g2.drawString(is2,(int)(bx+(barW2-fmi.stringWidth(is2))/2), baseY+14);
                    }
                }

                // ── 飞线（交换弧线）──────────────────────────────────────────
                java.util.Iterator<float[]> flit = flyLines.iterator();
                while (flit.hasNext()) {
                    float[] fl = flit.next();
                    fl[4]--;
                    if (fl[4]<=0){flit.remove();continue;}
                    float fp = 1f - fl[4]/fl[5];
                    // 贝塞尔曲线
                    float cpX = (fl[0]+fl[2])/2f;
                    float cpY = Math.min(fl[1],fl[3]) - 40 - Math.abs(fl[2]-fl[0])*0.25f;
                    java.awt.geom.Path2D.Float path = new java.awt.geom.Path2D.Float();
                    // 只画到进度 fp 处
                    int steps2=20; float prevX=fl[0],prevY=fl[1];
                    for (int st=1;st<=steps2*fp;st++) {
                        float t2=(float)st/steps2;
                        float nx2=(1-t2)*(1-t2)*fl[0]+2*(1-t2)*t2*cpX+t2*t2*fl[2];
                        float ny2=(1-t2)*(1-t2)*fl[1]+2*(1-t2)*t2*cpY+t2*t2*fl[3];
                        float alpha2 = fl[4]/fl[5];
                        g2.setStroke(new BasicStroke(2f));
                        g2.setColor(new Color((int)fl[6],(int)fl[7],(int)fl[8],(int)(alpha2*200)));
                        g2.drawLine((int)prevX,(int)prevY,(int)nx2,(int)ny2);
                        prevX=nx2; prevY=ny2;
                    }
                    g2.setStroke(new BasicStroke(1));
                }

                // ── 波纹 ─────────────────────────────────────────────────────
                java.util.Iterator<float[]> rit = ripples.iterator();
                while (rit.hasNext()) {
                    float[] rp = rit.next();
                    rp[2] += (rp[3]-rp[2])*0.08f;
                    rp[4]--;
                    if (rp[4]<=0){rit.remove();continue;}
                    float ra = rp[4]/rp[5];
                    g2.setColor(new Color((int)rp[6],(int)rp[7],(int)rp[8],(int)(ra*120)));
                    g2.setStroke(new BasicStroke(2f*(ra)));
                    int ri2=(int)rp[2];
                    g2.drawOval((int)rp[0]-ri2,(int)rp[1]-ri2,ri2*2,ri2*2);
                    g2.setStroke(new BasicStroke(1));
                }

                // ── 粒子 ─────────────────────────────────────────────────────
                java.util.Iterator<float[]> pit = particles.iterator();
                while (pit.hasNext()) {
                    float[] p2 = pit.next();
                    p2[0]+=p2[2]; p2[1]+=p2[3]; p2[3]+=0.28f; p2[4]--;
                    if (p2[4]<=0){pit.remove();continue;}
                    float pa = p2[4]/p2[5];
                    g2.setColor(new Color((int)p2[6],(int)p2[7],(int)p2[8],(int)(pa*220)));
                    int psz = Math.max(2,(int)(pa*(p2.length>9?p2[9]:4)));
                    g2.fillOval((int)p2[0]-psz/2,(int)p2[1]-psz/2,psz,psz);
                }

                // ── 消息框 ───────────────────────────────────────────────────
                String msg = fMsgs.get(animFrame[0]);
                Font msgFont = cnFont(Font.BOLD,14);
                g2.setFont(msgFont);
                FontMetrics fmM = g2.getFontMetrics();
                int msgMaxW2 = W-100;
                String dispMsg = msg;
                while(fmM.stringWidth(dispMsg)>msgMaxW2&&dispMsg.length()>4) dispMsg=dispMsg.substring(0,dispMsg.length()-1);
                if(!dispMsg.equals(msg)) dispMsg=dispMsg.substring(0,dispMsg.length()-1)+"…";
                int mw2=fmM.stringWidth(dispMsg)+32, mh2=36;
                int mx2=(W-mw2)/2, my2=H-(int)(H*0.13f)-mh2-16;
                // 背景
                g2.setColor(new Color(12,14,30,(int)(animAlpha[0]*220)));
                g2.fillRoundRect(mx2,my2,mw2,mh2,12,12);
                g2.setPaint(new GradientPaint(mx2,my2,new Color(99,102,241,(int)(animAlpha[0]*120)),mx2+mw2,my2,new Color(139,92,246,(int)(animAlpha[0]*60))));
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(mx2,my2,mw2,mh2,12,12);
                g2.setStroke(new BasicStroke(1));
                // 文字（带发光）
                g2.setFont(msgFont);
                g2.setColor(new Color(0,0,0,(int)(animAlpha[0]*60)));
                g2.drawString(dispMsg, mx2+17, my2+(mh2+fmM.getAscent()-fmM.getDescent())/2+1);
                g2.setColor(new Color(210,220,255,(int)(animAlpha[0]*255)));
                g2.drawString(dispMsg, mx2+16, my2+(mh2+fmM.getAscent()-fmM.getDescent())/2);

                // ── 进度条 ───────────────────────────────────────────────────
                int pbY2=H-10, pbH2=5, pbX2=30, pbW2=W-60;
                g2.setColor(new Color(20,24,44));
                g2.fillRoundRect(pbX2,pbY2,pbW2,pbH2,4,4);
                float pct2 = TOTAL<=1?1f:(float)animFrame[0]/(TOTAL-1);
                g2.setPaint(new GradientPaint(pbX2,0,ACCENT_INDIGO,pbX2+pbW2,0,ACCENT_VIOLET));
                g2.fillRoundRect(pbX2,pbY2,(int)(pbW2*pct2),pbH2,4,4);
                // 进度条亮点
                if (pct2>0&&pct2<1) {
                    int dotX=pbX2+(int)(pbW2*pct2);
                    g2.setColor(new Color(200,200,255,200));
                    g2.fillOval(dotX-4,pbY2-2,8,pbH2+4);
                }
                String fStr=(animFrame[0]+1)+"/"+TOTAL;
                g2.setFont(monoFont(Font.PLAIN,11));
                g2.setColor(TEXT_DIM);
                FontMetrics fmPb=g2.getFontMetrics();
                g2.drawString(fStr,W-28-fmPb.stringWidth(fStr),pbY2-6);
            }
        };
        canvas.setBackground(new Color(8,10,22));

        // ── 动画定时器（逻辑 tick：平滑插值，60fps）─────────────────────────
        javax.swing.Timer animTick = new javax.swing.Timer(16, null);

        // ── 播放控制状态 ─────────────────────────────────────────────────────
        final boolean[] playing  = {false};
        final int[]     playDelay = {600};   // 每帧停留时间 ms（默认 600ms）
        final long[]    lastAdv  = {0};

        animTick.addActionListener(ev -> {
            // 消息淡入
            if (animAlpha[0] < 1f) { animAlpha[0] = Math.min(1f, animAlpha[0]+0.06f); canvas.repaint(); }

            // spring 动效 + 闪光倒计时
            boolean needRepaint = !particles.isEmpty() || !ripples.isEmpty() || !flyLines.isEmpty() || scanAlpha[0]>0.01f;
            int[] arr3 = frames.get(animFrame[0]);
            for (int i=0; i<N; i++) {
                float target = (float)Math.abs(arr3[i])/GMAX;
                float diff = target - barCur[i];
                barVel[i] += diff*0.30f; barVel[i] *= 0.72f; barCur[i] += barVel[i];
                if (Math.abs(barVel[i])>0.001f || Math.abs(diff)>0.001f) needRepaint=true;
                if (flashTimer[i]>0) { flashTimer[i]--; needRepaint=true; }
            }
            if (needRepaint) canvas.repaint();

            // 自动播放
            if (playing[0]) {
                long now = System.currentTimeMillis();
                if (now - lastAdv[0] >= playDelay[0]) {
                    lastAdv[0] = now;
                    if (animFrame[0] < TOTAL-1) {
                        advanceFrame(animFrame, frames, fColors, barCur, barVel, barAlpha, animAlpha,
                                flashTimer, scanX, scanAlpha, particles, ripples, flyLines, canvas, N, GMAX);
                    } else { playing[0] = false; }
                }
            }
        });
        animTick.start();
        dlg.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) { animTick.stop(); }
        });

        // ── 控制栏 ──────────────────────────────────────────────────────────
        JPanel ctrl = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(new Color(13,16,28)); g2.fillRect(0,0,getWidth(),getHeight());
                g2.setColor(new Color(30,36,60)); g2.drawLine(0,0,getWidth(),0);
            }
        };
        ctrl.setOpaque(false);
        ctrl.setBorder(BorderFactory.createEmptyBorder(10,24,12,24));

        // 左侧：图例
        JPanel lgd = new JPanel(new FlowLayout(FlowLayout.LEFT,12,0));
        lgd.setOpaque(false);
        String[][] legendItems2 = {{"比较中","250,180,30"},{"已排序","52,211,153"},{"关键元素","255,90,90"},{"未处理","99,102,241"}};
        for (String[] li : legendItems2) {
            String[] rgb = li[1].split(",");
            Color lc = new Color(Integer.parseInt(rgb[0].trim()),Integer.parseInt(rgb[1].trim()),Integer.parseInt(rgb[2].trim()));
            JLabel ll = new JLabel() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = aa(g);
                    g2.setColor(new Color(lc.getRed(),lc.getGreen(),lc.getBlue(),35));
                    g2.fillRoundRect(0,2,getWidth(),getHeight()-4,6,6);
                    g2.setColor(lc); g2.fillOval(5,(getHeight()-8)/2,8,8);
                    g2.setFont(getFont()); g2.setColor(new Color(180,190,220));
                    FontMetrics fm=g2.getFontMetrics();
                    g2.drawString(li[0], 17, (getHeight()+fm.getAscent()-fm.getDescent())/2);
                }
                @Override public Dimension getPreferredSize() {
                    FontMetrics fm=getFontMetrics(getFont());
                    return new Dimension(17+fm.stringWidth(li[0])+8, 24);
                }
            };
            ll.setFont(cnFont(Font.PLAIN,12));
            lgd.add(ll);
        }
        ctrl.add(lgd, BorderLayout.WEST);

        // 中间：播放按钮组
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER,10,0));
        btns.setOpaque(false);

        // 速度滑块
        javax.swing.JSlider speedSlider = new javax.swing.JSlider(100,1200,600);
        speedSlider.setOpaque(false);
        speedSlider.setPreferredSize(new Dimension(100,24));
        speedSlider.setForeground(TEXT_DIM);
        speedSlider.addChangeListener(e2 -> playDelay[0] = 1300 - speedSlider.getValue());
        JLabel speedLbl = new JLabel("速度");
        speedLbl.setFont(cnFont(Font.PLAIN,12)); speedLbl.setForeground(TEXT_DIM);

        JButton prevBtn  = actionBtn("◀ 上一帧", new Color(50,55,90));
        JButton playBtn  = actionBtn("▶  播放",  ACCENT_GREEN);
        JButton nextBtn  = actionBtn("下一帧 ▶", new Color(50,55,90));
        JButton resetBtn = actionBtn("↺ 重置",   new Color(80,40,40));
        prevBtn.setPreferredSize(new Dimension(100,38));
        playBtn.setPreferredSize(new Dimension(110,38));
        nextBtn.setPreferredSize(new Dimension(100,38));
        resetBtn.setPreferredSize(new Dimension(90,38));

        prevBtn.addActionListener(e2 -> {
            playing[0]=false; playBtn.setText("▶  播放");
            if (animFrame[0]>0) {
                animFrame[0]--;
                spawnParticles(particles, ripples, flyLines, frames.get(animFrame[0]),
                        fColors.get(animFrame[0]), canvas.getWidth(), canvas.getHeight(), N, GMAX,
                        flashTimer, scanX, scanAlpha);
                animAlpha[0]=0; canvas.repaint();
            }
        });
        nextBtn.addActionListener(e2 -> {
            playing[0]=false; playBtn.setText("▶  播放");
            if (animFrame[0]<TOTAL-1) {
                advanceFrame(animFrame, frames, fColors, barCur, barVel, barAlpha, animAlpha,
                        flashTimer, scanX, scanAlpha, particles, ripples, flyLines, canvas, N, GMAX);
            }
        });
        playBtn.addActionListener(e2 -> {
            playing[0] = !playing[0];
            playBtn.setText(playing[0] ? "⏸  暂停" : "▶  播放");
            if (playing[0]) lastAdv[0] = System.currentTimeMillis();
        });
        resetBtn.addActionListener(e2 -> {
            playing[0]=false; playBtn.setText("▶  播放");
            animFrame[0]=0; animAlpha[0]=1f;
            int[] a0 = frames.get(0);
            for (int i=0;i<N;i++) { barCur[i]=(float)Math.abs(a0[i])/GMAX; barVel[i]=0; flashTimer[i]=0; }
            particles.clear(); ripples.clear(); flyLines.clear();
            scanAlpha[0]=0f; canvas.repaint();
        });

        btns.add(resetBtn); btns.add(prevBtn); btns.add(playBtn); btns.add(nextBtn);
        btns.add(speedLbl); btns.add(speedSlider);
        ctrl.add(btns, BorderLayout.CENTER);

        // 右侧：关闭
        JButton closeBtn2 = actionBtn("关闭", new Color(60,66,100));
        closeBtn2.setPreferredSize(new Dimension(80,36));
        closeBtn2.addActionListener(e2 -> { animTick.stop(); dlg.dispose(); });
        JPanel cw2 = new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
        cw2.setOpaque(false); cw2.add(closeBtn2);
        ctrl.add(cw2, BorderLayout.EAST);

        root.add(canvas, BorderLayout.CENTER);
        root.add(ctrl, BorderLayout.SOUTH);
        dlg.setContentPane(root);
        dlg.setVisible(true);
    }

    /** [FIX-15] 推进一帧：spring弹跳 + 粒子爆炸 + 波纹 + 飞线 + 扫描光束 */
    private void advanceFrame(int[] animFrame,
                              java.util.List<int[]> frames,
                              java.util.List<int[]> fColors,
                              float[] barCur, float[] barVel, float[] barAlpha, float[] animAlpha,
                              float[] flashTimer, float[] scanX, float[] scanAlpha,
                              java.util.List<float[]> particles,
                              java.util.List<float[]> ripples,
                              java.util.List<float[]> flyLines,
                              JPanel canvas, int N2, int GMAX) {
        animFrame[0]++;
        animAlpha[0] = 0f;
        spawnParticles(particles, ripples, flyLines,
                frames.get(animFrame[0]), fColors.get(animFrame[0]),
                canvas.getWidth(), canvas.getHeight(), N2, GMAX,
                flashTimer, scanX, scanAlpha);
        canvas.repaint();
    }

    /** [FIX-15] 在高亮元素位置喷射粒子 + 生成波纹 + 飞线 + 扫描光束 */
    private void spawnParticles(java.util.List<float[]> particles,
                                java.util.List<float[]> ripples,
                                java.util.List<float[]> flyLines,
                                int[] arr, int[] cs,
                                int W, int H, int N2, int GMAX,
                                float[] flashTimer, float[] scanX, float[] scanAlpha) {
        if (arr == null) return;
        int baseY = H - (int)(H * 0.13f);
        int padL = 36, padR = 30;
        float totalW = W - padL - padR;
        float barW   = Math.max(4, totalW / N2 - 3);
        float gap    = (totalW - barW * N2) / Math.max(N2-1, 1);

        java.util.Random rng = new java.util.Random();

        // 收集高亮位置
        java.util.List<Integer> highlighted = new java.util.ArrayList<>();
        for (int i=0; i<N2 && i<cs.length; i++) if (cs[i]==1||cs[i]==3) highlighted.add(i);

        for (int i=0; i<N2; i++) {
            if (cs==null||i>=cs.length) continue;
            int state = cs[i];
            if (state==0) continue;

            float bx   = padL + i*(barW+gap) + barW/2f;
            float rawH = (float)Math.abs(arr[i])/GMAX;
            float bh   = rawH*(baseY-40);
            float byTop = baseY - bh;

            Color pc = state==1?new Color(255,200,40):(state==2?new Color(52,230,160):new Color(255,80,80));

            // 闪光倒计时
            if (i < flashTimer.length) flashTimer[i] = 12;

            // 粒子爆炸（高亮元素顶部喷射）
            int count = state==3 ? 18 : (state==1 ? 12 : 5);
            for (int p=0; p<count; p++) {
                float angle = (float)(Math.random()*Math.PI*2);
                float speed = 1.5f + (float)(Math.random()*3.5f);
                float vx = (float)Math.cos(angle)*speed;
                float vy = (float)Math.sin(angle)*speed - 2f;
                int life = 18 + rng.nextInt(14);
                float sz = 2.5f + rng.nextFloat()*3f;
                particles.add(new float[]{bx, byTop, vx, vy, life, life,
                        pc.getRed(), pc.getGreen(), pc.getBlue(), sz});
            }

            // 波纹（底部扩散）
            if (state==2||state==3) {
                int rLife = 30;
                ripples.add(new float[]{bx, (float)baseY, 3, barW*2.5f, rLife, rLife,
                        pc.getRed(), pc.getGreen(), pc.getBlue()});
            }
        }

        // 飞线：两个高亮元素之间画交换弧
        if (highlighted.size()==2) {
            int i1=highlighted.get(0), i2=highlighted.get(1);
            float x1 = padL + i1*(barW+gap) + barW/2f;
            float x2 = padL + i2*(barW+gap) + barW/2f;
            float rawH1 = (float)Math.abs(arr[i1])/GMAX;
            float rawH2 = (float)Math.abs(arr[i2])/GMAX;
            float y1 = baseY - rawH1*(baseY-40);
            float y2 = baseY - rawH2*(baseY-40);
            int fLife = 28;
            Color fc = cs[i1]==3 ? new Color(255,80,80) : new Color(255,200,40);
            flyLines.add(new float[]{x1,y1,x2,y2, fLife,fLife, fc.getRed(),fc.getGreen(),fc.getBlue()});
        }

        // 扫描光束（每次换帧时）
        if (highlighted.size()>0) {
            int idx0 = highlighted.get(0);
            scanX[0] = (padL + idx0*(barW+gap) + barW/2f) / W;
            scanAlpha[0] = 0.7f;
        } else {
            // 全绿（排序完成）：全屏扫描
            scanX[0] = 0.5f; scanAlpha[0] = 0.4f;
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    //  底部控制面板 (演示模式)
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildControlPanel() {
        JPanel p = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(BG_CARD); g2.fillRoundRect(0,0,getWidth(),getHeight(),16,16);
                g2.setColor(BORDER);  g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,16,16);
                g2.setPaint(new GradientPaint(40,0,ACCENT_INDIGO,getWidth()-40,0,ACCENT_VIOLET));
                g2.setStroke(new BasicStroke(2)); g2.drawLine(40,0,getWidth()-40,0);
            }
        };
        p.setOpaque(false); p.setPreferredSize(new Dimension(0,150));
        p.setBorder(BorderFactory.createEmptyBorder(10,24,10,24));

        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6,8,6,8); c.fill = GridBagConstraints.HORIZONTAL;

        c.gridy=0; c.gridx=0; c.gridwidth=1; c.weightx=0; c.fill=GridBagConstraints.NONE;
        p.add(ctrlLabel("样本输入:"), c);
        c.gridx=1; c.gridwidth=4; c.weightx=1; c.fill=GridBagConstraints.HORIZONTAL;
        inputField = styledField("用于图形演示的少量整数，逗号/空格分隔...");
        p.add(inputField, c);
        c.gridx=5; c.gridwidth=1; c.weightx=0; c.fill=GridBagConstraints.NONE;
        JButton applyBtn = actionBtn("应用", ACCENT_INDIGO); applyBtn.addActionListener(e -> applyInput()); p.add(applyBtn, c);
        c.gridx=6;
        JButton randBtn = actionBtn("随机", ACCENT_VIOLET); randBtn.addActionListener(e -> generateRandomArray(24)); p.add(randBtn, c);

        c.gridy=1; c.gridx=0; c.fill=GridBagConstraints.NONE;
        p.add(ctrlLabel("播放倍速:"), c);
        c.gridx=1; c.gridwidth=2; c.fill=GridBagConstraints.HORIZONTAL;
        p.add(speedSlider(), c);
        c.gridx=3; c.gridwidth=1; c.fill=GridBagConstraints.NONE;
        startPauseBtn = actionBtn("播放", ACCENT_GREEN); startPauseBtn.addActionListener(e -> toggleAnim()); p.add(startPauseBtn, c);
        c.gridx=4;
        JButton rst = actionBtn("重置", ACCENT_RED); rst.addActionListener(e -> { stopAnim(); generateRandomArray(array.length); resetSteps(); }); p.add(rst, c);
        c.gridx=5;
        JButton stp = actionBtn("单步", ACCENT_AMBER); stp.addActionListener(e -> stepForward()); p.add(stp, c);
        c.gridx=6;
        JButton procBtn = actionBtn("显示过程", new Color(20, 160, 160));
        procBtn.setPreferredSize(new Dimension(130, 42));
        procBtn.addActionListener(e -> showProcessDialog());
        p.add(procBtn, c);

        return p;
    }

    // ── [FIX-16] 主界面动画面板（弹窗动画全移植）────────────────────────────
    class VisualizationPanel extends JPanel {

        // 动画粒子系统字段
        final float[] vpBarCur    = new float[0];   // 占位，实际用 vpBarCurDyn
        float[]       vpBarCurDyn;
        float[]       vpBarVel;
        float[]       vpFlash;
        float[]       vpScanX     = {0f};
        float[]       vpScanA     = {0f};
        float         vpMsgAlpha  = 1f;
        int           vpLastStep  = -1;
        final java.util.List<float[]> vpParticles = new java.util.ArrayList<>();
        final java.util.List<float[]> vpRipples   = new java.util.ArrayList<>();
        final java.util.List<float[]> vpFlyLines  = new java.util.ArrayList<>();
        Rectangle     vpProgressHitRect;
        boolean       vpDraggingProgress;

        // 每帧驱动：60fps 物理 tick（不能在初始化器内自引用，延迟到构造函数中 start）
        private final javax.swing.Timer vpTick = new javax.swing.Timer(16, null);

        VisualizationPanel() {
            setOpaque(false);
            MouseAdapter progressMouse = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    vpDraggingProgress = vpProgressHitRect != null && vpProgressHitRect.contains(e.getPoint());
                    if (vpDraggingProgress) seekProgress(e);
                }
                @Override public void mouseDragged(MouseEvent e) { if (vpDraggingProgress) seekProgress(e); }
                @Override public void mouseReleased(MouseEvent e) { vpDraggingProgress = false; }
                @Override public void mouseMoved(MouseEvent e) {
                    setCursor(vpProgressHitRect != null && vpProgressHitRect.contains(e.getPoint())
                            ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                            : Cursor.getDefaultCursor());
                }
                @Override public void mouseExited(MouseEvent e) { setCursor(Cursor.getDefaultCursor()); }
            };
            addMouseListener(progressMouse);
            addMouseMotionListener(progressMouse);
            // 在构造函数里注册 listener，避免字段初始化器中自引用
            vpTick.addActionListener(ev -> {
                boolean dirty = false;
                if (array == null) { vpTick.stop(); return; }
                int n2 = array.length;
                ensureArrays(n2);
                if (!vpParticles.isEmpty()||!vpRipples.isEmpty()||!vpFlyLines.isEmpty()||vpScanA[0]>0.01f) dirty=true;
                if (vpMsgAlpha < 1f) { vpMsgAlpha = Math.min(1f, vpMsgAlpha+0.07f); dirty=true; }
                // spring 插值
                int maxV2=1, minV2=0;
                for (int v:array){if(v>maxV2)maxV2=v; if(v<minV2)minV2=v;}
                if(maxV2==minV2) maxV2=minV2+1;
                float rng2 = maxV2-minV2;
                for (int i=0;i<n2;i++) {
                    float target2 = (float)(array[i]-minV2)/rng2;
                    float diff2   = target2 - vpBarCurDyn[i];
                    vpBarVel[i]  += diff2*0.28f; vpBarVel[i]*=0.74f; vpBarCurDyn[i]+=vpBarVel[i];
                    if(vpBarCurDyn[i]<0) vpBarCurDyn[i]=0;
                    if(Math.abs(vpBarVel[i])>0.001f||Math.abs(diff2)>0.001f) dirty=true;
                    if(vpFlash[i]>0){vpFlash[i]--;dirty=true;}
                }
                if(vpScanA[0]>0.01f){vpScanA[0]*=0.88f;dirty=true;}
                if(dirty) repaint();
            });
            vpTick.start();
        }

        private void seekProgress(MouseEvent e) {
            if (currentSortType.isEmpty() || array == null || array.length == 0) return;
            if (sortSteps == null || sortSteps.isEmpty()) {
                prepareSortSteps();
                currentStep = 0;
            }
            if (sortSteps == null || sortSteps.isEmpty()) return;
            Rectangle r = vpProgressHitRect;
            if (r == null) r = new Rectangle(40, getHeight() - 24, Math.max(1, getWidth() - 80), 21);
            int rel = Math.max(0, Math.min(r.width, e.getX() - r.x));
            int target = Math.max(0, Math.min(sortSteps.size(), Math.round(rel * sortSteps.size() / (float) r.width)));
            jumpToStep(target);
        }

        private void ensureArrays(int n2) {
            if (vpBarCurDyn==null||vpBarCurDyn.length!=n2) {
                vpBarCurDyn = new float[n2]; vpBarVel = new float[n2]; vpFlash = new float[n2];
                if (array!=null){ int maxV3=1,minV3=0; for(int v:array){if(v>maxV3)maxV3=v;if(v<minV3)minV3=v;} if(maxV3==minV3)maxV3=minV3+1; float r3=maxV3-minV3; for(int i=0;i<n2;i++) vpBarCurDyn[i]=(float)(array[i]-minV3)/r3; }
            }
        }

        /** 当 currentStep 推进时调用，触发粒子/波纹/飞线/扫描光 */
        void onStepChanged() {
            if (array==null) return;
            int n2=array.length; ensureArrays(n2);
            if(colorState==null||colorState.length!=n2) return;
            vpMsgAlpha = 0f;
            int W=getWidth(), H=getHeight();
            int baseY = H - (int)(H*0.14f);
            int padL=40,padR=40; float totalW2=W-padL-padR;
            float barW2=Math.max(4,totalW2/n2-2);
            float gap2=(totalW2-barW2*n2)/Math.max(n2-1,1);
            int maxV2=1,minV2=0; for(int v:array){if(v>maxV2)maxV2=v;if(v<minV2)minV2=v;} if(maxV2==minV2)maxV2=minV2+1;
            float rng2=maxV2-minV2;
            java.util.Random rng=new java.util.Random();
            java.util.List<Integer> hi=new java.util.ArrayList<>();
            for(int i=0;i<n2;i++) if(colorState[i]==1||colorState[i]==3) hi.add(i);
            for(int i=0;i<n2;i++){
                if(colorState[i]==0) continue;
                float bx2=padL+i*(barW2+gap2)+barW2/2f;
                float rawH2=(float)(array[i]-minV2)/rng2;
                float byTop=(baseY-40)-rawH2*(baseY-40)+40;
                vpFlash[i]=12;
                Color pc=colorState[i]==1?new Color(255,200,40):(colorState[i]==2?new Color(52,230,160):new Color(255,80,80));
                int cnt=colorState[i]==3?18:(colorState[i]==1?12:5);
                for(int p=0;p<cnt;p++){
                    float ang=(float)(Math.random()*Math.PI*2);
                    float spd=1.5f+(float)(Math.random()*3.5f);
                    int life=18+rng.nextInt(14); float sz=2.5f+rng.nextFloat()*3f;
                    vpParticles.add(new float[]{bx2,byTop,(float)Math.cos(ang)*spd,(float)Math.sin(ang)*spd-2f,life,life,pc.getRed(),pc.getGreen(),pc.getBlue(),sz});
                }
                if(colorState[i]==2||colorState[i]==3){
                    int rl=30;
                    vpRipples.add(new float[]{bx2,baseY,3,barW2*2.5f,rl,rl,pc.getRed(),pc.getGreen(),pc.getBlue()});
                }
            }
            if(hi.size()==2){
                int i1=hi.get(0),i2=hi.get(1);
                float x1p=padL+i1*(barW2+gap2)+barW2/2f, x2p=padL+i2*(barW2+gap2)+barW2/2f;
                float y1p=(baseY-40)-(float)(array[i1]-minV2)/rng2*(baseY-40)+40;
                float y2p=(baseY-40)-(float)(array[i2]-minV2)/rng2*(baseY-40)+40;
                Color fc=colorState[i1]==3?new Color(255,80,80):new Color(255,200,40);
                vpFlyLines.add(new float[]{x1p,y1p,x2p,y2p,28,28,fc.getRed(),fc.getGreen(),fc.getBlue()});
            }
            if(!hi.isEmpty()){
                int idx0=hi.get(0); vpScanX[0]=(padL+idx0*(barW2+gap2)+barW2/2f)/W; vpScanA[0]=0.65f;
            } else { vpScanX[0]=0.5f; vpScanA[0]=0.3f; }
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = aa(g);
            int W=getWidth(), H=getHeight();

            // ── 深空背景 ──────────────────────────────────────────────────────
            g2.setPaint(new GradientPaint(0,0,new Color(8,10,22),0,H,new Color(14,16,34)));
            g2.fillRoundRect(0,0,W,H,18,18);
            // 星点
            java.util.Random sr=new java.util.Random(42);
            g2.setColor(new Color(255,255,255,22));
            for(int si=0;si<55;si++){int sx2=(int)(sr.nextFloat()*W),sy2=(int)(sr.nextFloat()*(H*0.5f));int ss=sr.nextInt(2)+1;g2.fillOval(sx2,sy2,ss,ss);}
            // 外边框
            g2.setColor(new Color(40,46,72)); g2.setStroke(new BasicStroke(1)); g2.drawRoundRect(0,0,W-1,H-1,18,18);

            if (array==null||array.length==0) { drawEmpty(g2); return; }

            int n=array.length; ensureArrays(n);
            int maxV=1,minV=0; for(int v:array){if(v>maxV)maxV=v;if(v<minV)minV=v;} if(maxV==minV)maxV=minV+1;
            float range=maxV-minV;
            int padL=40,padR=40,padT=70;
            int baseY = H-(int)(H*0.14f);
            float totalW=W-padL-padR;
            float barW=Math.max(4,totalW/n-2);
            float gap=(totalW-barW*n)/Math.max(n-1,1);

            // ── 网格 ──────────────────────────────────────────────────────────
            g2.setStroke(new BasicStroke(1,0,0,1,new float[]{3,9},0));
            for(int gi=1;gi<=4;gi++){
                int gy=baseY-(int)((baseY-padT)*gi/4.0f);
                g2.setColor(new Color(30,38,62,(gi==4?70:35)));
                g2.drawLine(padL,gy,W-padR,gy);
            }
            g2.setStroke(new BasicStroke(1));
            // 基线
            g2.setPaint(new GradientPaint(padL,0,ACCENT_INDIGO,W-padR,0,ACCENT_VIOLET));
            g2.setStroke(new BasicStroke(1.8f)); g2.drawLine(padL,baseY,W-padR,baseY); g2.setStroke(new BasicStroke(1));

            // ── 扫描光束 ──────────────────────────────────────────────────────
            if(vpScanA[0]>0.01f){
                int sx2=(int)(vpScanX[0]*W);
                float sa=vpScanA[0];
                for(int gw=16;gw>=1;gw--) { g2.setColor(new Color(99,102,241,(int)(sa*(26-gw)))); g2.fillRect(sx2-gw,padT,gw*2,baseY-padT); }
                g2.setPaint(new GradientPaint(sx2-1,0,new Color(180,180,255,(int)(sa*255)),sx2+1,0,new Color(99,102,241,(int)(sa*100))));
                g2.fillRect(sx2-1,padT,2,baseY-padT);
            }

            // ── 柱子 ──────────────────────────────────────────────────────────
            for(int i=0;i<n;i++){
                float cur=vpBarCurDyn!=null?vpBarCurDyn[i]:(float)(array[i]-minV)/range;
                float bh=Math.max(3f,cur*(baseY-padT-10));
                float bx=padL+i*(barW+gap), by=baseY-bh;
                int state=(colorState!=null&&i<colorState.length)?colorState[i]:0;
                Color c1,c2,glowC;
                switch(state){
                    case 1:c1=new Color(255,200,40);c2=new Color(200,110,0);glowC=new Color(255,200,40,50);break;
                    case 2:c1=new Color(52,230,160);c2=new Color(10,130,80);glowC=new Color(52,230,160,40);break;
                    case 3:c1=new Color(255,80,80);c2=new Color(170,20,20);glowC=new Color(255,80,80,50);break;
                    default:c1=new Color(99,102,241);c2=new Color(50,55,170);glowC=new Color(99,102,241,25);break;
                }
                // 闪光
                if(vpFlash!=null&&i<vpFlash.length&&vpFlash[i]>0){
                    g2.setColor(new Color(255,255,255,(int)(vpFlash[i]/12f*80)));
                    g2.fillRoundRect((int)(bx-2),(int)(by-2),(int)(barW+4),(int)(bh+4),6,6);
                }
                // 发光晕
                if(state==1||state==3){
                    for(int gl=5;gl>=1;gl--){g2.setColor(new Color(glowC.getRed(),glowC.getGreen(),glowC.getBlue(),28-gl*4));g2.fillRoundRect((int)(bx-gl*2),(int)(by-gl*2),(int)(barW+gl*4),(int)(bh+gl*4),8,8);}
                }
                // 渐变柱体
                g2.setPaint(new GradientPaint(bx,by,c1,bx,baseY,c2));
                g2.fillRoundRect((int)bx,(int)by,(int)barW,(int)bh+1,5,5);
                // 顶部高光
                g2.setPaint(new GradientPaint(bx,by,new Color(255,255,255,65),bx+barW*0.5f,by,new Color(255,255,255,0)));
                g2.fillRoundRect((int)bx+1,(int)by+1,Math.max(2,(int)(barW*0.45f)),Math.min(8,(int)(bh*0.18f)),3,3);
                // 底部反光
                g2.setColor(new Color(c1.getRed(),c1.getGreen(),c1.getBlue(),25));
                g2.fillRect((int)bx,baseY+1,(int)barW,4);
                // 数值标签
                if(barW>=16){
                    int fs2=Math.max(9,Math.min(14,(int)(barW/3)));
                    g2.setFont(monoFont(Font.BOLD,fs2));
                    FontMetrics fmv=g2.getFontMetrics();
                    String vs=String.valueOf(array[i]);
                    float vx2=bx+(barW-fmv.stringWidth(vs))/2f;
                    float vy2=by-5;
                    if(vy2>padT+4){
                        Color vc=state==2?new Color(52,230,160):(state==1?new Color(255,200,40):(state==3?new Color(255,120,120):new Color(160,170,220)));
                        g2.setColor(new Color(0,0,0,70)); g2.drawString(vs,(int)vx2+1,(int)vy2+1);
                        g2.setColor(vc); g2.drawString(vs,(int)vx2,(int)vy2);
                    }
                }
                // 索引标签
                if(barW>=22){
                    g2.setFont(monoFont(Font.PLAIN,9));
                    FontMetrics fmi=g2.getFontMetrics();
                    String is2="["+i+"]"; int iw2=fmi.stringWidth(is2);
                    g2.setColor(new Color(50,60,100));
                    g2.drawString(is2,(int)(bx+(barW-iw2)/2f),baseY+14);
                }
            }

            // ── 飞线（贝塞尔弧）──────────────────────────────────────────────
            java.util.Iterator<float[]> flit=vpFlyLines.iterator();
            while(flit.hasNext()){
                float[] fl=flit.next(); fl[4]--;
                if(fl[4]<=0){flit.remove();continue;}
                float fp=1f-fl[4]/fl[5];
                float cpX2=(fl[0]+fl[2])/2f;
                float cpY2=Math.min(fl[1],fl[3])-40-Math.abs(fl[2]-fl[0])*0.25f;
                float prevX2=fl[0],prevY2=fl[1]; int steps3=20;
                for(int st=1;st<=steps3*fp;st++){
                    float t3=(float)st/steps3;
                    float nx3=(1-t3)*(1-t3)*fl[0]+2*(1-t3)*t3*cpX2+t3*t3*fl[2];
                    float ny3=(1-t3)*(1-t3)*fl[1]+2*(1-t3)*t3*cpY2+t3*t3*fl[3];
                    g2.setStroke(new BasicStroke(2f));
                    g2.setColor(new Color((int)fl[6],(int)fl[7],(int)fl[8],(int)(fl[4]/fl[5]*200)));
                    g2.drawLine((int)prevX2,(int)prevY2,(int)nx3,(int)ny3);
                    prevX2=nx3; prevY2=ny3;
                }
                g2.setStroke(new BasicStroke(1));
            }

            // ── 波纹 ──────────────────────────────────────────────────────────
            java.util.Iterator<float[]> rit=vpRipples.iterator();
            while(rit.hasNext()){
                float[] rp=rit.next(); rp[2]+=(rp[3]-rp[2])*0.08f; rp[4]--;
                if(rp[4]<=0){rit.remove();continue;}
                float ra=rp[4]/rp[5];
                g2.setColor(new Color((int)rp[6],(int)rp[7],(int)rp[8],(int)(ra*100)));
                g2.setStroke(new BasicStroke(1.8f*ra));
                int ri2=(int)rp[2]; g2.drawOval((int)rp[0]-ri2,(int)rp[1]-ri2,ri2*2,ri2*2);
                g2.setStroke(new BasicStroke(1));
            }

            // ── 粒子 ──────────────────────────────────────────────────────────
            java.util.Iterator<float[]> pit=vpParticles.iterator();
            while(pit.hasNext()){
                float[] p2=pit.next(); p2[0]+=p2[2]; p2[1]+=p2[3]; p2[3]+=0.28f; p2[4]--;
                if(p2[4]<=0){pit.remove();continue;}
                float pa=p2[4]/p2[5];
                g2.setColor(new Color((int)p2[6],(int)p2[7],(int)p2[8],(int)(pa*210)));
                int psz=Math.max(2,(int)(pa*(p2.length>9?p2[9]:4)));
                g2.fillOval((int)p2[0]-psz/2,(int)p2[1]-psz/2,psz,psz);
            }

            // ── 图例 + 算法名 ──────────────────────────────────────────────────
            drawLegend(g2);
            if(!currentSortType.isEmpty()){
                g2.setFont(cnFont(Font.BOLD,18)); g2.setColor(new Color(99,102,241,120));
                FontMetrics fmA=g2.getFontMetrics();
                String dA=currentSortType;
                int maxAW=W/3; while(fmA.stringWidth(dA)>maxAW&&dA.length()>1) dA=dA.substring(0,dA.length()-1);
                if(!dA.equals(currentSortType)) dA+="…";
                g2.drawString(dA,24,28);
            }

            // ── 进度条 ────────────────────────────────────────────────────────
            if(sortSteps!=null&&!sortSteps.isEmpty()){
                float pct=(float)currentStep/sortSteps.size();
                int pbY=H-16,pbX=padL,pbW2=W-padL-padR,pbH2=5;
                vpProgressHitRect = new Rectangle(pbX, pbY - 8, pbW2, pbH2 + 16);
                g2.setColor(new Color(20,24,44)); g2.fillRoundRect(pbX,pbY,pbW2,pbH2,4,4);
                g2.setPaint(new GradientPaint(pbX,0,ACCENT_INDIGO,pbX+pbW2,0,ACCENT_VIOLET));
                g2.fillRoundRect(pbX,pbY,(int)(pbW2*pct),pbH2,4,4);
                if(pct>0&&pct<1){int dotX=pbX+(int)(pbW2*pct);g2.setColor(new Color(200,200,255,200));g2.fillOval(dotX-4,pbY-2,8,pbH2+4);}
                g2.setFont(monoFont(Font.PLAIN,11)); g2.setColor(TEXT_DIM);
                String sTxt=currentStep+"/"+sortSteps.size();
                FontMetrics fmP=g2.getFontMetrics();
                g2.drawString(sTxt,W-20-fmP.stringWidth(sTxt),pbY-4);

                // ── 消息框 ────────────────────────────────────────────────────
                String msg2=(stepMessages!=null&&currentStep>0&&currentStep<=stepMessages.size())?stepMessages.get(currentStep-1):"";
                if(!msg2.isEmpty()){
                    Font mf=cnFont(Font.BOLD,14); g2.setFont(mf);
                    FontMetrics fmM=g2.getFontMetrics();
                    String dm=msg2; int maxMW=W-100;
                    while(fmM.stringWidth(dm)>maxMW&&dm.length()>4) dm=dm.substring(0,dm.length()-1);
                    if(!dm.equals(msg2)) dm=dm.substring(0,dm.length()-1)+"…";
                    int mw2=fmM.stringWidth(dm)+32,mh2=36;
                    int mx2=(W-mw2)/2,my2=pbY-mh2-8;
                    // 背景
                    g2.setColor(new Color(12,14,30,(int)(vpMsgAlpha*215)));
                    g2.fillRoundRect(mx2,my2,mw2,mh2,12,12);
                    g2.setPaint(new GradientPaint(mx2,my2,new Color(99,102,241,(int)(vpMsgAlpha*110)),mx2+mw2,my2,new Color(139,92,246,(int)(vpMsgAlpha*55))));
                    g2.setStroke(new BasicStroke(1.5f)); g2.drawRoundRect(mx2,my2,mw2,mh2,12,12); g2.setStroke(new BasicStroke(1));
                    // 文字
                    g2.setFont(mf);
                    g2.setColor(new Color(0,0,0,(int)(vpMsgAlpha*55))); g2.drawString(dm,mx2+17,my2+(mh2+fmM.getAscent()-fmM.getDescent())/2+1);
                    g2.setColor(new Color(210,220,255,(int)(vpMsgAlpha*255))); g2.drawString(dm,mx2+16,my2+(mh2+fmM.getAscent()-fmM.getDescent())/2);
                }
            }
        }

        private void drawLegend(Graphics2D g2) {
            String[] lb={"未处理","比较中","已排序","关键元素"};
            Color[]  cl={BAR_DEFAULT,BAR_COMPARING,BAR_SORTED,BAR_ACTIVE};
            Font font=cnFont(Font.PLAIN,12); g2.setFont(font);
            FontMetrics fm=g2.getFontMetrics();
            int dotSz=10,dotGap=5,iPad=12; int tW=0;
            int[] iw=new int[lb.length];
            for(int i=0;i<lb.length;i++){iw[i]=dotSz+dotGap+fm.stringWidth(lb[i]);tW+=iw[i];}
            tW+=iPad*(lb.length-1);
            int ry=20,rx=getWidth()-tW-18;
            for(int i=0;i<lb.length;i++){
                g2.setColor(new Color(cl[i].getRed(),cl[i].getGreen(),cl[i].getBlue(),160));
                g2.fillOval(rx,ry,dotSz,dotSz);
                g2.setColor(cl[i]); g2.setStroke(new BasicStroke(1)); g2.drawOval(rx,ry,dotSz,dotSz);
                g2.setFont(font); g2.setColor(TEXT_SEC);
                g2.drawString(lb[i],rx+dotSz+dotGap,ry+fm.getAscent()-1);
                rx+=iw[i]+iPad;
            }
        }
        private void drawEmpty(Graphics2D g2) {
            String m="请在左侧选择算法进行教学演示";
            g2.setFont(cnFont(Font.PLAIN,20)); g2.setColor(new Color(60,68,98));
            FontMetrics fm=g2.getFontMetrics(); g2.drawString(m,(getWidth()-fm.stringWidth(m))/2,getHeight()/2);
        }
    }

    private void prepareSortSteps() {
        sortSteps=new ArrayList<>(); colorSteps=new ArrayList<>(); stepMessages=new ArrayList<>(); int[] a=array.clone();
        switch(currentSortType){
            case "直接插入排序": visDirectInsert(a);    break;
            case "折半插入排序": visBinaryInsert(a);    break;
            case "希尔排序":     visShellSort(a);       break;
            case "冒泡排序":     visBubbleSort(a);      break;
            case "快速排序":     visQuickSort(a);       break;
            case "直接选择排序": visDirectSelect(a);    break;
            case "堆排序":       visHeapSort(a);        break;
            case "归并排序":     visMergeSort(a);       break;
            case "基数排序":     visRadixSort(a);       break;
        }
    }
    private void snap(int[] a,int[] c){snap(a,c,"");}
    private void snap(int[] a,int[] c,String msg){sortSteps.add(a.clone());colorSteps.add(c.clone());stepMessages.add(msg);}

    private void visDirectInsert(int[] arr) {
        int n=arr.length; int[] c=new int[n];
        snap(arr,c,"初始序列");
        for(int i=1;i<n;i++){
            int key=arr[i];
            Arrays.fill(c,0); for(int k=0;k<i;k++) c[k]=2; c[i]=3;
            snap(arr,c,"第"+i+"趟: 取出待插入元素 key="+key+"，在已排序区[0.."+(i-1)+"]中查找插入位置");
            int j=i-1;
            while(j>=0&&arr[j]>key){
                Arrays.fill(c,0); for(int k=0;k<i;k++)c[k]=2; c[j]=1;c[j+1]=3;
                snap(arr,c,"第"+i+"趟: arr["+j+"]="+arr[j]+" > key="+key+"，后移 arr["+(j+1)+"]=arr["+j+"]");
                arr[j+1]=arr[j]; j--;
            }
            arr[j+1]=key;
            Arrays.fill(c,0); for(int k=0;k<=i;k++)c[k]=2;
            snap(arr,c,"第"+i+"趟: key="+key+" 插入到位置 "+(j+1)+"，已排序区扩展到[0.."+i+"]");
        }
        Arrays.fill(c,2); snap(arr,c,"直接插入排序完成");
    }

    private void visBinaryInsert(int[] arr) {
        int n=arr.length; int[] c=new int[n];
        snap(arr,c,"初始序列");
        for(int i=1;i<n;i++){
            int key=arr[i];
            Arrays.fill(c,0); for(int k=0;k<i;k++)c[k]=2; c[i]=3;
            snap(arr,c,"第"+i+"趟: 取出 key="+key+"，在已排序区[0.."+(i-1)+"]中折半查找插入位置");
            int lo=0,hi=i-1;
            while(lo<=hi){
                int mid=(lo+hi)>>>1;
                Arrays.fill(c,0); for(int k=0;k<i;k++)c[k]=2; c[i]=3;c[mid]=1;
                String cmp = arr[mid]<=key ? "arr[mid]="+arr[mid]+"<=key，low=mid+1=>"+(mid+1) : "arr[mid]="+arr[mid]+">key，high=mid-1=>"+(mid-1);
                snap(arr,c,"折半: low="+lo+" high="+hi+" mid="+mid+"，"+cmp);
                if(arr[mid]<=key)lo=mid+1; else hi=mid-1;
            }
            snap(arr,c,"折半查找结束，插入位置 low="+lo+"，将["+lo+".."+(i-1)+"]后移一位");
            for(int j=i;j>lo;j--){ arr[j]=arr[j-1]; Arrays.fill(c,0); for(int k=0;k<=i;k++)c[k]=2; c[j]=1; snap(arr,c,"后移 arr["+j+"]=arr["+(j-1)+"]"); }
            arr[lo]=key; Arrays.fill(c,0); for(int k=0;k<=i;k++)c[k]=2;
            snap(arr,c,"第"+i+"趟: key="+key+" 插入到位置 "+lo+"，已排序区[0.."+i+"]");
        }
        Arrays.fill(c,2); snap(arr,c,"折半插入排序完成");
    }

    private void visShellSort(int[] arr) {
        int n=arr.length; int[] c=new int[n];
        snap(arr,c,"初始序列");
        int h=1; while(h<n/3) h=h*3+1;
        int pass=0;
        while(h>=1){
            pass++;
            snap(arr,c,"第"+pass+"趟希尔排序，增量 h="+h+"，对各子序列（步长"+h+"）分别做直接插入排序");
            for(int i=h;i<n;i++){
                int key=arr[i];
                Arrays.fill(c,0); for(int k=i%h;k<n;k+=h)c[k]=1; c[i]=3;
                snap(arr,c,"h="+h+" 子序列: 取出 arr["+i+"]="+key+"，在步长"+h+"的子序列中查找位置");
                int j=i;
                while(j>=h&&arr[j-h]>key){
                    arr[j]=arr[j-h];
                    Arrays.fill(c,0);c[j]=1;c[j-h]=3;
                    snap(arr,c,"arr["+(j-h)+"]="+arr[j]+" > key="+key+"，后移 arr["+j+"]=arr["+(j-h)+"]");
                    j-=h;
                }
                arr[j]=key;
                Arrays.fill(c,0); c[j]=2;
                snap(arr,c,"key="+key+" 插入到位置 "+j+"，h="+h+" 子序列局部有序");
            }
            h/=3;
        }
        Arrays.fill(c,2); snap(arr,c,"希尔排序完成");
    }

    // ── 播放控制 ──────────────────────────────────────────────────────────────
    private void toggleAnim(){if(isRunning)pauseAnim(); else startAnim();}
    private void startAnim(){
        if(currentSortType.isEmpty()){warn("请先选择排序算法!");return;}
        if(array==null||array.length==0){warn("请先输入或生成数据!");return;}
        if(sortSteps==null||currentStep>=sortSteps.size()){prepareSortSteps();currentStep=0;}
        isRunning=true; startPauseBtn.setText("暂停"); updateStatus("演示中: "+currentSortType,ACCENT_AMBER);
        animTimer=new javax.swing.Timer(animDelay,e->{
            if(currentStep<sortSteps.size()){array=sortSteps.get(currentStep);colorState=colorSteps.get(currentStep);currentStep++;refreshInfo();vizPanel.onStepChanged();vizPanel.repaint();}
            else finishAnim();
        });
        animTimer.start();
    }
    private void pauseAnim(){isRunning=false;if(animTimer!=null)animTimer.stop();startPauseBtn.setText("继续");updateStatus("已暂停",TEXT_SEC);}
    private void stopAnim(){isRunning=false;if(animTimer!=null){animTimer.stop();animTimer=null;}startPauseBtn.setText("播放");}
    private void finishAnim(){stopAnim();updateStatus("演示完成!",ACCENT_GREEN);}
    private void jumpToStep(int step){
        if(sortSteps==null||sortSteps.isEmpty())return;
        currentStep=Math.max(0,Math.min(step,sortSteps.size()));
        int idx=currentStep==0?0:currentStep-1;
        array=sortSteps.get(idx);
        colorState=colorSteps.get(idx);
        refreshInfo();
        vizPanel.onStepChanged();
        vizPanel.repaint();
    }
    private void stepForward(){
        if(currentSortType.isEmpty()){warn("请先选择排序算法!");return;}
        if(array==null||array.length==0){warn("请先输入或生成数据!");return;}
        if(sortSteps==null||sortSteps.isEmpty()){prepareSortSteps();currentStep=0;}
        if(currentStep<sortSteps.size()){array=sortSteps.get(currentStep);colorState=colorSteps.get(currentStep);currentStep++;refreshInfo();vizPanel.onStepChanged();vizPanel.repaint();if(currentStep>=sortSteps.size())finishAnim();}
    }
    private void resetSteps(){sortSteps=null;stepMessages=null;currentStep=0;colorState=new int[array!=null?array.length:0];refreshInfo();vizPanel.repaint();}
    private void refreshInfo(){
        int t=sortSteps!=null?sortSteps.size():0;
        stepLabel.setText("<html><font color='#94A3B8'>内存步骤:</font>&nbsp;&nbsp;<font color='#E2E8F0'>"+currentStep+" / "+t+"</font></html>");
        arraySizeLabel.setText("<html><font color='#94A3B8'>视觉元素:</font>&nbsp;&nbsp;<font color='#E2E8F0'>"+(array!=null?array.length:0)+"</font></html>");
    }
    private void generateRandomArray(int size){
        size=Math.max(5,Math.min(size,80));array=new int[size];Random r=new Random();
        for(int i=0;i<size;i++)array[i]=r.nextInt(99)+1;
        colorState=new int[size];sortSteps=null;currentStep=0;refreshInfo();vizPanel.repaint();
    }
    private void applyInput(){
        String s=inputField.getText().trim();if(s.isEmpty()){warn("请输入数字序列!");return;}
        try{
            String[] parts=s.split("[,\\s;]+");int[]na=new int[parts.length];
            for(int i=0;i<parts.length;i++)na[i]=Integer.parseInt(parts[i].trim());
            if(na.length>200){warn("视觉模式最多 200 个元素！大文件请使用极速处理模式！");return;}
            array=na;colorState=new int[na.length];sortSteps=null;currentStep=0;
            refreshInfo();vizPanel.repaint();updateStatus("已应用 "+na.length+" 个元素",ACCENT_CYAN);
        }catch(Exception ex){warn("格式错误！请输入整数。");}
    }

    // ════════════════════════════════════════════════════════════════════════
    //  自定义组件
    // ════════════════════════════════════════════════════════════════════════
    class SidebarButton extends JButton {
        final String name,desc,icon; final boolean enabled; boolean hov=false;
        SidebarButton(String name,String desc,String icon,boolean enabled){
            this.name=name;this.desc=desc;this.icon=icon;this.enabled=enabled;
            setPreferredSize(new Dimension(240,70));setMaximumSize(new Dimension(240,70));setMinimumSize(new Dimension(240,70));
            setBorderPainted(false);setContentAreaFilled(false);setFocusPainted(false);
            setCursor(enabled?Cursor.getPredefinedCursor(Cursor.HAND_CURSOR):Cursor.getDefaultCursor());
            addMouseListener(new MouseAdapter(){@Override public void mouseEntered(MouseEvent e){if(enabled){hov=true;repaint();}}@Override public void mouseExited(MouseEvent e){hov=false;repaint();}});
            if(enabled)addActionListener(e->{currentCategory=name;refreshSubMenu(name);subMenuPanel.setVisible(true);sidebarButtons.forEach(Component::repaint);});
        }
        @Override protected void paintComponent(Graphics g){
            Graphics2D g2=aa(g);boolean sel=currentCategory.equals(name);
            if(sel){g2.setPaint(new GradientPaint(0,0,new Color(79,84,190,200),getWidth(),0,new Color(130,80,230,200)));g2.fillRoundRect(0,0,getWidth(),getHeight(),14,14);g2.setColor(new Color(255,255,255,60));g2.setStroke(new BasicStroke(1));g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,14,14);}
            else if(hov){g2.setColor(new Color(99,102,241,35));g2.fillRoundRect(0,0,getWidth(),getHeight(),14,14);g2.setColor(new Color(99,102,241,80));g2.setStroke(new BasicStroke(1));g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,14,14);}
            else{g2.setColor(new Color(255,255,255,4));g2.fillRoundRect(0,0,getWidth(),getHeight(),14,14);}

            // ── 图标 (纯几何图形绘制) ──────────────────────────────────────────
            int cx = 22, cy = getHeight()/2;
            g2.setColor(sel ? Color.WHITE : (enabled ? ACCENT_INDIGO : TEXT_DIM));
            g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if ("down".equals(icon)) {
                g2.drawLine(cx, cy-5, cx, cy+5);
                g2.drawLine(cx-4, cy+1, cx, cy+5);
                g2.drawLine(cx+4, cy+1, cx, cy+5);
            } else if ("swap".equals(icon)) {
                g2.drawLine(cx-5, cy-2, cx+3, cy-2);
                g2.drawLine(cx+3, cy-2, cx+1, cy-4);
                g2.drawLine(cx-3, cy+2, cx+5, cy+2);
                g2.drawLine(cx-3, cy+2, cx-1, cy+4);
            } else if ("circle".equals(icon)) {
                g2.drawOval(cx-5, cy-5, 10, 10);
                g2.drawOval(cx-1, cy-1, 2, 2);
            } else if ("merge".equals(icon)) {
                g2.drawOval(cx-5, cy-5, 10, 10);
                g2.drawLine(cx, cy-4, cx, cy+4);
                g2.drawLine(cx-4, cy, cx+4, cy);
            } else if ("grid".equals(icon)) {
                g2.drawRect(cx-5, cy-5, 10, 10);
                g2.drawLine(cx, cy-5, cx, cy+5);
                g2.drawLine(cx-5, cy, cx+5, cy);
            }

            // ── 主名称 ───────────────────────────────────────────────────────
            Font fName = cnFont(Font.BOLD, 15);
            Font fDesc = uiFont(Font.PLAIN, 12);
            FontMetrics fmN = g2.getFontMetrics(fName);
            FontMetrics fmD = g2.getFontMetrics(fDesc);
            int textX = 48, maxTextW = getWidth() - textX - 8;
            int blockH = fmN.getHeight() + 2 + fmD.getHeight();
            int baseY  = (getHeight() - blockH) / 2 + fmN.getAscent();
            g2.setFont(fName);
            g2.setColor(sel ? Color.WHITE : (enabled ? TEXT_PRI : TEXT_DIM));
            String dispName = name;
            while (fmN.stringWidth(dispName) > maxTextW && dispName.length() > 1)
                dispName = dispName.substring(0, dispName.length()-1);
            if (!dispName.equals(name)) dispName = dispName.substring(0,dispName.length()-1) + "…";
            g2.drawString(dispName, textX, baseY);
            // ── 英文副标题 ───────────────────────────────────────────────────
            g2.setFont(fDesc);
            g2.setColor(sel ? new Color(255,255,255,185) : (enabled ? TEXT_SEC : new Color(70,75,95)));
            g2.drawString(desc, textX, baseY + 2 + fmD.getAscent());
            // ── 「即将推出」角标 ──────────────────────────────
            if (!enabled) {
                Font fTag = cnFont(Font.PLAIN, 10);
                FontMetrics fmT = g2.getFontMetrics(fTag);
                String tag = "即将推出";
                int tw = fmT.stringWidth(tag) + 10;
                int tagX = getWidth() - tw - 8, tagY = (getHeight() - 18) / 2;
                g2.setColor(new Color(80,85,110,120));
                g2.fillRoundRect(tagX, tagY, tw, 18, 6, 6);
                g2.setFont(fTag); g2.setColor(new Color(100,108,140));
                g2.drawString(tag, tagX + 5, tagY + fmT.getAscent() + 1);
            }
        }
    }

    class SubMenuButton extends JButton {
        final String name, eng, cmp; final boolean enabled; boolean hov = false;
        private static final int PAD_V = 10, LINE_GAP = 3;
        SubMenuButton(String name, String eng, String cmp, boolean enabled) {
            this.name = name; this.eng = eng; this.cmp = cmp; this.enabled = enabled;
            setBorderPainted(false); setContentAreaFilled(false); setFocusPainted(false);
            setCursor(enabled ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { if (enabled) { hov = true;  repaint(); } }
                @Override public void mouseExited (MouseEvent e) {               hov = false; repaint(); }
            });
        }
        @Override public Dimension getPreferredSize() {
            FontMetrics fmN = getFontMetrics(cnFont(Font.BOLD, 14));
            FontMetrics fmS = getFontMetrics(uiFont(Font.PLAIN, 11));
            FontMetrics fmC = getFontMetrics(cnFont(Font.PLAIN, 11));
            String stable = "稳定性: " + getStability(name);
            int maxTxtW = Math.max(fmN.stringWidth(name),
                    Math.max(Math.max(fmS.stringWidth(eng), fmS.stringWidth(cmp)), fmC.stringWidth(stable)));
            int w = Math.max(maxTxtW + 28, 158);
            int h = PAD_V * 2 + fmN.getHeight() + LINE_GAP
                    + fmS.getHeight() + LINE_GAP
                    + fmS.getHeight() + LINE_GAP
                    + fmS.getHeight()
                    + (enabled ? 0 : LINE_GAP + getFontMetrics(cnFont(Font.PLAIN, 10)).getHeight())
                    + PAD_V;
            return new Dimension(w, h);
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = aa(g);
            boolean sel = currentSortType.equals(name);
            if (sel) {
                g2.setPaint(new GradientPaint(0, 0, ACCENT_INDIGO, getWidth(), getHeight(), ACCENT_VIOLET));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.setColor(new Color(255,255,255,40));
                g2.setStroke(new BasicStroke(1));
                g2.drawLine(8, 1, getWidth()-8, 1);
            } else if (hov) {
                g2.setColor(new Color(99,102,241,50));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.setColor(new Color(99,102,241,110));
                g2.setStroke(new BasicStroke(1));
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 10, 10);
            } else {
                g2.setColor(enabled ? new Color(32,37,58) : new Color(20,24,38));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.setColor(enabled ? new Color(50,55,80) : new Color(32,37,52));
                g2.setStroke(new BasicStroke(1));
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 10, 10);
            }
            Font fName = cnFont(Font.BOLD, 14);
            Font fSub  = uiFont(Font.PLAIN, 11);
            Font fTag  = cnFont(Font.PLAIN, 10);
            Font fCnSub = cnFont(Font.PLAIN, 11);
            FontMetrics fmN = g2.getFontMetrics(fName);
            FontMetrics fmS = g2.getFontMetrics(fSub);
            FontMetrics fmT = g2.getFontMetrics(fTag);
            FontMetrics fmC = g2.getFontMetrics(fCnSub);
            int cy = PAD_V + fmN.getAscent();
            g2.setFont(fName);
            g2.setColor(sel ? Color.WHITE : (enabled ? TEXT_PRI : TEXT_DIM));
            g2.drawString(name, (getWidth() - fmN.stringWidth(name)) / 2, cy);
            cy += fmN.getHeight() + LINE_GAP + fmS.getAscent();
            g2.setFont(fSub);
            g2.setColor(sel ? new Color(255,255,255,195) : (enabled ? TEXT_SEC : TEXT_DIM));
            g2.drawString(eng, (getWidth() - fmS.stringWidth(eng)) / 2, cy);
            cy += fmS.getHeight() + LINE_GAP;
            int badgeW = fmS.stringWidth(cmp) + 14, badgeH = fmS.getHeight() + 2;
            int badgeX = (getWidth() - badgeW) / 2, badgeY = cy - fmS.getAscent() - 1;
            if (sel) {
                g2.setColor(new Color(255,255,255,28));
            } else if (enabled) {
                g2.setColor(new Color(99,102,241,35));
            } else {
                g2.setColor(new Color(40,44,60));
            }
            g2.fillRoundRect(badgeX, badgeY, badgeW, badgeH, 6, 6);
            g2.setFont(fSub);
            g2.setColor(sel ? new Color(255,255,255,220) : (enabled ? ACCENT_INDIGO : TEXT_DIM));
            g2.drawString(cmp, (getWidth() - fmS.stringWidth(cmp)) / 2, cy);
            cy += fmS.getHeight() + LINE_GAP;
            String stable = "稳定性: " + getStability(name);
            g2.setFont(fCnSub);
            g2.setColor(sel ? new Color(255,255,255,210) :
                    ("稳定".equals(getStability(name)) ? ACCENT_GREEN : ACCENT_AMBER));
            g2.drawString(stable, (getWidth() - fmC.stringWidth(stable)) / 2, cy);
            if (!enabled) {
                cy += fmS.getHeight() + LINE_GAP + fmT.getAscent();
                g2.setFont(fTag);
                g2.setColor(new Color(80,85,110));
                g2.drawString("即将推出", (getWidth() - fmT.stringWidth("即将推出")) / 2, cy);
            }
        }
    }

    static class ExcelSheetHandler extends DefaultHandler {
        private final List<Integer> values = new ArrayList<>();
        private int skippedCells = 0;
        private boolean inV = false, skipCell = false;
        private final StringBuilder buf = new StringBuilder(32);

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attrs) {
            String nm = qName.contains(":") ? qName.substring(qName.lastIndexOf(':') + 1) : qName;
            if ("c".equals(nm)) {
                String t = attrs.getValue("t");
                skipCell = t != null && (t.equals("s") || t.equals("inlineStr")
                        || t.equals("str") || t.equals("b") || t.equals("e"));
                if (skipCell) skippedCells++;
            } else if ("v".equals(nm) && !skipCell) {
                inV = true;
                buf.setLength(0);
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (inV) buf.append(ch, start, length);
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            String nm = qName.contains(":") ? qName.substring(qName.lastIndexOf(':') + 1) : qName;
            if ("v".equals(nm) && inV) {
                inV = false;
                String text = buf.toString().trim();
                int dot = text.indexOf('.');
                if (dot > 0) text = text.substring(0, dot);
                try {
                    values.add(Integer.parseInt(text));
                } catch (NumberFormatException ignored) {
                    skippedCells++;
                }
            }
        }

        public int[] getResult() {
            int[] arr = new int[values.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = values.get(i);
            return arr;
        }
        public int getSkipped() { return skippedCells; }
    }

    static class GradientPanel extends JPanel {
        final Color a,b;final boolean h;
        GradientPanel(Color a,Color b,boolean h){this.a=a;this.b=b;this.h=h;setOpaque(false);}
        @Override protected void paintComponent(Graphics g){Graphics2D g2=(Graphics2D)g;g2.setPaint(h?new GradientPaint(0,0,a,getWidth(),0,b):new GradientPaint(0,0,a,0,getHeight(),b));g2.fillRect(0,0,getWidth(),getHeight());}
    }

    // ── 工具方法 ──────────────────────────────────────────────────────────────
    static Graphics2D aa(Graphics g){Graphics2D g2=(Graphics2D)g;g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);return g2;}
    static Color brighter(Color c,float f){return new Color(Math.min(255,(int)(c.getRed()*(1+f))),Math.min(255,(int)(c.getGreen()*(1+f))),Math.min(255,(int)(c.getBlue()*(1+f))));}
    static Color darker(Color c,float f){return new Color(Math.max(0,(int)(c.getRed()*(1-f))),Math.max(0,(int)(c.getGreen()*(1-f))),Math.max(0,(int)(c.getBlue()*(1-f))));}
    private void updateStatus(String t,Color c){statusLabel.setText(t);statusLabel.setForeground(c);}
    private void warn(String m) { darkWarn(this, m); }

    static void darkWarn(Component parent, String message) {
        JDialog dlg = buildDarkDialog(SwingUtilities.getWindowAncestor(parent), "系统提示", message,
                2, new String[]{"确 定"});
        dlg.setVisible(true);
    }

    static boolean darkConfirm(Component parent, String title, String message, int iconType) {
        final boolean[] result = {false};
        JDialog dlg = buildDarkDialog(SwingUtilities.getWindowAncestor(parent), title, message,
                iconType, new String[]{"是(Y)", "否(N)"});
        for (Component c : ((JPanel) dlg.getContentPane().getComponent(2)).getComponents()) {
            if (c instanceof JButton btn) {
                btn.addActionListener(e -> {
                    result[0] = btn.getText().startsWith("是");
                    dlg.dispose();
                });
            }
        }
        dlg.setVisible(true);
        return result[0];
    }

    private static JDialog buildDarkDialog(Window owner, String title, String message,
                                           int iconType, String[] btnLabels) {
        JDialog dlg = new JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setUndecorated(false);
        dlg.setResizable(false);

        JPanel root = new JPanel(new BorderLayout(0, 0)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(new Color(18, 22, 36));
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        root.setOpaque(false);
        root.setBorder(BorderFactory.createLineBorder(new Color(99, 102, 241, 120), 1));

        JPanel header = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setPaint(new GradientPaint(0, 0, new Color(30, 28, 70), getWidth(), 0, new Color(18, 22, 36)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(99, 102, 241, 60));
                g2.drawLine(0, getHeight()-1, getWidth(), getHeight()-1);
            }
        };
        header.setOpaque(false);
        header.setPreferredSize(new Dimension(0, 52));
        header.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 16));

        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (iconType > 0) {
                    Graphics2D g2 = aa(g);
                    int cx = 12, cy = getHeight()/2;
                    g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    if (iconType == 1) { // 文件夹
                        g2.setColor(new Color(99, 102, 241));
                        g2.drawRect(cx-7, cy-4, 14, 10);
                        g2.drawLine(cx-7, cy-1, cx+7, cy-1);
                        g2.drawLine(cx-7, cy-4, cx-3, cy-4);
                        g2.drawLine(cx-3, cy-4, cx-1, cy-6);
                        g2.drawLine(cx-1, cy-6, cx+3, cy-6);
                    } else if (iconType == 2) { // 警告
                        g2.setColor(new Color(245, 158, 11));
                        Polygon p = new Polygon();
                        p.addPoint(cx, cy-6); p.addPoint(cx-7, cy+6); p.addPoint(cx+7, cy+6);
                        g2.drawPolygon(p);
                        g2.drawLine(cx, cy-2, cx, cy+2);
                        g2.drawLine(cx, cy+4, cx, cy+4);
                    }
                }
            }
        };
        titlePanel.setOpaque(false);
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(cnFont(Font.BOLD, 16));
        titleLbl.setForeground(new Color(248, 250, 252));
        titleLbl.setBorder(BorderFactory.createEmptyBorder(0, iconType > 0 ? 24 : 0, 0, 0));
        titlePanel.add(titleLbl);
        header.add(titlePanel, BorderLayout.CENTER);

        JPanel body = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)) {
            @Override protected void paintComponent(Graphics g) {
                aa(g).setColor(new Color(18, 22, 36));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(24, 28, 16, 28));

        String html = "<html><body style='font-family:" + FONT_CN + ";font-size:14pt;"
                + "color:#E2E8F0;line-height:1.7;white-space:nowrap;'>"
                + message.replace("\n", "<br>&nbsp;")
                + "</body></html>";
        JLabel msgLbl = new JLabel(html);
        msgLbl.setForeground(new Color(226, 232, 240));
        body.add(msgLbl);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(new Color(18, 22, 36));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(40, 46, 70));
                g2.drawLine(0, 0, getWidth(), 0);
            }
        };
        btnRow.setOpaque(false);
        btnRow.setBorder(BorderFactory.createEmptyBorder(12, 20, 16, 20));
        btnRow.setPreferredSize(new Dimension(0, 58));

        boolean[] firstBtn = {true};
        for (String label : btnLabels) {
            boolean isPrimary = firstBtn[0];
            firstBtn[0] = false;
            JButton btn = new JButton(label) {
                boolean hov = false;
                {
                    addMouseListener(new MouseAdapter() {
                        @Override public void mouseEntered(MouseEvent e) { hov = true;  repaint(); }
                        @Override public void mouseExited (MouseEvent e) { hov = false; repaint(); }
                    });
                    addActionListener(e -> dlg.dispose());
                }
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = aa(g);
                    if (isPrimary) {
                        Color base = hov ? new Color(120, 122, 255) : new Color(99, 102, 241);
                        g2.setPaint(new GradientPaint(0, 0, brighter(base, 0.1f), 0, getHeight(), darker(base, 0.2f)));
                    } else {
                        g2.setColor(hov ? new Color(44, 50, 76) : new Color(32, 37, 58));
                    }
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                    if (!isPrimary) {
                        g2.setColor(new Color(55, 62, 90)); g2.setStroke(new BasicStroke(1));
                        g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 8, 8);
                    }
                    g2.setFont(cnFont(Font.BOLD, 14));
                    g2.setColor(Color.WHITE);
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(getText(), (getWidth()-fm.stringWidth(getText()))/2,
                            (getHeight()+fm.getAscent()-fm.getDescent())/2);
                }
            };
            btn.setPreferredSize(new Dimension(100, 36));
            btn.setBorderPainted(false); btn.setContentAreaFilled(false); btn.setFocusPainted(false);
            btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btnRow.add(btn);
        }

        root.add(header, BorderLayout.NORTH);
        root.add(body,   BorderLayout.CENTER);
        root.add(btnRow, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        dlg.pack();
        dlg.setMinimumSize(new Dimension(420, dlg.getHeight()));
        dlg.setLocationRelativeTo(owner);
        return dlg;
    }
    private JLabel pill(String t,Color c){JLabel l=new JLabel(t){
        @Override public Dimension getPreferredSize(){
            FontMetrics fm=getFontMetrics(getFont());
            return new Dimension(fm.stringWidth(getText())+30, 32);}
        @Override protected void paintComponent(Graphics g){
            Graphics2D g2=aa(g);Color col=getForeground();
            g2.setColor(new Color(col.getRed(),col.getGreen(),col.getBlue(),22));
            g2.fillRoundRect(0,0,getWidth(),getHeight(),getHeight(),getHeight());
            g2.setColor(new Color(col.getRed(),col.getGreen(),col.getBlue(),75));
            g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());
            g2.setFont(getFont());g2.setColor(col);
            FontMetrics fm=g2.getFontMetrics();
            g2.drawString(getText(),(getWidth()-fm.stringWidth(getText()))/2,
                    (getHeight()+fm.getAscent()-fm.getDescent())/2);}};l.setFont(cnFont(Font.BOLD, 14));l.setForeground(c);
        l.setOpaque(false);return l;}
    private JLabel infoLine(String k,String v){JLabel l=new JLabel("<html><font color='#94A3B8'>"+k+"</font>&nbsp;&nbsp;<font color='#E2E8F0'>"+v+"</font></html>");l.setFont(cnFont(Font.PLAIN, 14));return l;}
    private JLabel ctrlLabel(String t){JLabel l=new JLabel(t);l.setFont(cnFont(Font.PLAIN, 15));l.setForeground(TEXT_SEC);return l;}
    private JTextField styledField(String ph){
        JTextField f=new JTextField(){
            @Override protected void paintComponent(Graphics g){Graphics2D g2=aa(g);g2.setColor(new Color(28,33,52));g2.fillRoundRect(0,0,getWidth(),getHeight(),8,8);super.paintComponent(g);if(getText().isEmpty()&&!isFocusOwner()){g2.setFont(cnFont(Font.PLAIN, 13));g2.setColor(TEXT_DIM);g2.drawString(ph,12,getHeight()/2+5);}}
            @Override protected void paintBorder(Graphics g){Graphics2D g2=aa(g);g2.setColor(isFocusOwner()?ACCENT_INDIGO:new Color(45,52,80));g2.setStroke(new BasicStroke(isFocusOwner()?1.5f:1f));g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,8,8);}
        };
        f.setOpaque(false);f.setForeground(TEXT_PRI);f.setCaretColor(ACCENT_INDIGO);f.setFont(cnFont(Font.PLAIN, 15));f.setBorder(BorderFactory.createEmptyBorder(4,12,4,12));f.setPreferredSize(new Dimension(0,42));return f;
    }

    private JButton actionBtn(String text, Color color) {
        JButton b = new JButton(text) {
            boolean hov = false;
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                Color c = hov ? brighter(color, 0.2f) : color;
                g2.setPaint(new GradientPaint(0, 0, brighter(c, 0.1f), 0, getHeight(), darker(c, 0.2f)));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                if (hov) {
                    g2.setColor(new Color(255, 255, 255, 30));
                    g2.fillRoundRect(0, 0, getWidth(), getHeight() / 2, 8, 8);
                }

                g2.setFont(cnFont(Font.BOLD, 14));
                String txt = getText();
                boolean hasIcon = txt.contains("应用") || txt.contains("随机") || txt.contains("播放")
                        || txt.contains("继续") || txt.contains("暂停") || txt.contains("重置")
                        || txt.contains("单步") || txt.contains("中止") || txt.contains("执行");
                FontMetrics fm = g2.getFontMetrics();
                int tw = fm.stringWidth(txt);
                int pad = hasIcon ? 20 : 0;
                int startX = (getWidth() - tw - pad) / 2;
                int startY = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;

                g2.setColor(isEnabled() ? Color.WHITE : new Color(120, 130, 150));
                g2.drawString(txt, startX + pad, startY);

                if (hasIcon) {
                    int cx = startX + pad / 2 - 4, cy = getHeight() / 2;
                    g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    if (txt.contains("应用")) {
                        g2.drawLine(cx - 4, cy, cx - 1, cy + 3); g2.drawLine(cx - 1, cy + 3, cx + 5, cy - 4);
                    } else if (txt.contains("随机")) {
                        g2.drawRoundRect(cx - 5, cy - 5, 10, 10, 3, 3);
                        g2.fillOval(cx - 3, cy - 3, 2, 2); g2.fillOval(cx + 1, cy + 1, 2, 2);
                        g2.fillOval(cx - 3, cy + 1, 2, 2); g2.fillOval(cx + 1, cy - 3, 2, 2); g2.fillOval(cx - 1, cy - 1, 2, 2);
                    } else if (txt.contains("播放") || txt.contains("继续")) {
                        Polygon p = new Polygon(); p.addPoint(cx - 3, cy - 5); p.addPoint(cx + 5, cy); p.addPoint(cx - 3, cy + 5); g2.fillPolygon(p);
                    } else if (txt.contains("暂停")) {
                        g2.fillRect(cx - 3, cy - 4, 2, 8); g2.fillRect(cx + 1, cy - 4, 2, 8);
                    } else if (txt.contains("重置")) {
                        g2.drawArc(cx - 4, cy - 4, 8, 8, 45, 270); g2.drawLine(cx, cy - 5, cx + 3, cy - 5); g2.drawLine(cx + 3, cy - 5, cx + 3, cy - 2);
                    } else if (txt.contains("单步")) {
                        g2.drawLine(cx - 4, cy, cx + 4, cy); g2.drawLine(cx + 1, cy - 3, cx + 4, cy); g2.drawLine(cx + 1, cy + 3, cx + 4, cy);
                    } else if (txt.contains("中止")) {
                        g2.fillOval(cx - 5, cy - 5, 10, 10);
                        g2.setColor(c);
                        g2.drawLine(cx - 3, cy, cx + 3, cy);
                    } else if (txt.contains("执行")) {
                        g2.drawOval(cx - 3, cy - 3, 6, 6); g2.drawLine(cx, cy - 5, cx, cy + 5); g2.drawLine(cx - 5, cy, cx + 5, cy);
                        g2.drawLine(cx - 3, cy - 3, cx + 3, cy + 3); g2.drawLine(cx - 3, cy + 3, cx + 3, cy - 3);
                    }
                }
            }
            {addMouseListener(new MouseAdapter(){@Override public void mouseEntered(MouseEvent e){if(isEnabled()){hov=true;repaint();}}@Override public void mouseExited(MouseEvent e){hov=false;repaint();}});}
        };
        b.setPreferredSize(new Dimension(110, 42));
        b.setBorderPainted(false); b.setContentAreaFilled(false); b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    private JButton fileBtn(String text){
        JButton b=new JButton(text){boolean hov=false;@Override protected void paintComponent(Graphics g){Graphics2D g2=aa(g);g2.setColor(hov?new Color(44,50,76):new Color(32,37,58));g2.fillRoundRect(0,0,getWidth(),getHeight(),8,8);g2.setColor(hov?ACCENT_INDIGO:new Color(55,62,90));g2.setStroke(new BasicStroke(1));g2.drawRoundRect(0,0,getWidth()-1,getHeight()-1,8,8);g2.setFont(cnFont(Font.PLAIN, 14));g2.setColor(hov?TEXT_PRI:TEXT_SEC);FontMetrics fm=g2.getFontMetrics();g2.drawString(getText(),(getWidth()-fm.stringWidth(getText()))/2,(getHeight()+fm.getAscent()-fm.getDescent())/2);}
            {addMouseListener(new MouseAdapter(){@Override public void mouseEntered(MouseEvent e){hov=true;repaint();}@Override public void mouseExited(MouseEvent e){hov=false;repaint();}});}};
        b.setPreferredSize(new Dimension(100,42));b.setBorderPainted(false);b.setContentAreaFilled(false);b.setFocusPainted(false);b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));return b;
    }
    private JPanel speedSlider(){
        JPanel box = new JPanel(new BorderLayout(8,0));
        box.setOpaque(false);
        JLabel valueLbl = new JLabel("1.00x");
        valueLbl.setFont(uiFont(Font.BOLD, 13));
        valueLbl.setForeground(ACCENT_CYAN);
        valueLbl.setHorizontalAlignment(SwingConstants.RIGHT);
        valueLbl.setPreferredSize(new Dimension(52,42));
        JSlider sl=new JSlider(25,300,100);sl.setOpaque(false);
        sl.setUI(new javax.swing.plaf.basic.BasicSliderUI(sl){
            @Override public void paintTrack(Graphics g){Graphics2D g2=aa(g);Rectangle tr=this.trackRect;int cy=tr.y+tr.height/2;g2.setColor(new Color(30,36,58));g2.fillRoundRect(tr.x,cy-4,tr.width,8,8,8);int tx=xPositionForValue(sl.getValue());g2.setPaint(new GradientPaint(tr.x,0,ACCENT_INDIGO,tx,0,ACCENT_VIOLET));g2.fillRoundRect(tr.x,cy-4,tx-tr.x,8,8,8);}
            @Override public void paintThumb(Graphics g){Graphics2D g2=aa(g);Rectangle tr=this.thumbRect;int cx=tr.x+tr.width/2,cy=tr.y+tr.height/2;g2.setColor(new Color(30,36,58));g2.fillOval(cx-11,cy-11,22,22);g2.setPaint(new GradientPaint(cx-8,cy-8,ACCENT_INDIGO,cx+8,cy+8,ACCENT_VIOLET));g2.fillOval(cx-9,cy-9,18,18);g2.setColor(new Color(255,255,255,180));g2.fillOval(cx-4,cy-4,8,8);}
        });
        sl.addChangeListener(e->{double speed=sl.getValue()/100.0;animDelay=Math.max(10,(int)Math.round(BASE_ANIM_DELAY/speed));valueLbl.setText(String.format(Locale.US,"%.2fx",speed));if(animTimer!=null)animTimer.setDelay(animDelay);});
        sl.setPreferredSize(new Dimension(0,42));
        box.add(sl, BorderLayout.CENTER);
        box.add(valueLbl, BorderLayout.EAST);
        return box;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  main
    // ════════════════════════════════════════════════════════════════════════
    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        Font uiFont = cnFont(Font.PLAIN, 14);
        Enumeration<Object> keys = UIManager.getDefaults().keys();
        while (keys.hasMoreElements()) {
            Object key = keys.nextElement();
            if (UIManager.get(key) instanceof javax.swing.plaf.FontUIResource)
                UIManager.put(key, uiFont);
        }
        UIManager.put("OptionPane.background",       new Color(20,24,38));
        UIManager.put("OptionPane.messageForeground", new Color(248,250,252));
        SwingUtilities.invokeLater(() -> new SortVisualizer().setVisible(true));
    }
}
