package com.cqu.chat;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/** 通过真实 Swing 事件展示私聊、群聊、图片、文件进度与断线剔除。 */
public class CaptureChatDemo {
    static final Path OUT = Path.of("evidence");
    static void pause(long ms) throws Exception { Thread.sleep(ms); }
    static List<JFrame> windows() {
        List<JFrame> result = new ArrayList<>();
        for (Window w : Window.getWindows()) if (w instanceof JFrame f && f.isShowing() && f.getTitle().startsWith("多人聊天系统")) result.add(f);
        result.sort(Comparator.comparing(f -> f.getTitle())); return result;
    }
    static Component find(Component root, String text) {
        if (root instanceof AbstractButton b && text.equals(b.getText())) return b;
        if (root instanceof Container c) for (Component child : c.getComponents()) { Component f = find(child, text); if (f != null) return f; }
        return null;
    }
    static List<Component> walk(Component root) {
        List<Component> result = new ArrayList<>(); result.add(root);
        if (root instanceof Container c) for (Component child : c.getComponents()) result.addAll(walk(child));
        return result;
    }
    static JList<?> onlineList(JFrame f) {
        for (Component c : walk(f)) if (c instanceof JList<?> list && list.getModel().getSize() > 0) return list;
        throw new IllegalStateException("未找到在线列表");
    }
    static JTextPane chatPane(JFrame f) {
        for (Component c : walk(f)) if (c instanceof JTextPane pane) return pane;
        throw new IllegalStateException("未找到聊天记录");
    }
    static boolean connected(JFrame f) {
        for (Component c : walk(f)) if (c instanceof JLabel label && label.getText().startsWith("已连接")) return true;
        return false;
    }
    static void click(JButton button) throws Exception { SwingUtilities.invokeAndWait(button::doClick); pause(400); }
    static void select(JFrame f, String... prefixes) throws Exception {
        JList<?> list = onlineList(f); List<Integer> indices = new ArrayList<>();
        for (int i=0;i<list.getModel().getSize();i++) for (String p : prefixes) if (list.getModel().getElementAt(i).toString().startsWith(p)) indices.add(i);
        int[] array = indices.stream().mapToInt(Integer::intValue).toArray();
        SwingUtilities.invokeAndWait(() -> list.setSelectedIndices(array));
    }
    static List<String> names(JFrame f, String... prefixes) {
        JList<?> list = onlineList(f); List<String> result = new ArrayList<>();
        for (int i=0;i<list.getModel().getSize();i++) for (String p : prefixes) if (list.getModel().getElementAt(i).toString().startsWith(p)) result.add(list.getModel().getElementAt(i).toString());
        return result;
    }
    static void capture(Component c, String name) throws Exception {
        BufferedImage image = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0,0,image.getWidth(),image.getHeight()); c.printAll(g); g.dispose();
        ImageIO.write(image, "png", OUT.resolve(name).toFile());
    }
    static JDialog progressDialog() {
        for (Window w : Window.getWindows()) if (w instanceof JDialog d && d.isShowing()) {
            for (Component c : walk(d)) if (c instanceof JProgressBar) return d;
        }
        return null;
    }
    static boolean received(String filename) throws Exception {
        if (!Files.exists(Path.of("received-files"))) return false;
        try (var paths = Files.walk(Path.of("received-files"))) {
            return paths.anyMatch(p -> p.getFileName().toString().equals(filename));
        }
    }
    static boolean chatContains(JFrame f, String text) { return chatPane(f).getText().contains(text); }
    public static void main(String[] args) throws Exception {
        System.setProperty("chat.chunkDelayMs", "40");
        Path received = Path.of("received-files");
        if (Files.exists(received)) {
            try (var paths = Files.walk(received)) {
                for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
        List<ChatClient> clients = new ArrayList<>();
        for (String name : List.of("Alice", "Bob", "Carol")) { ChatClient c = new ChatClient("127.0.0.1", name); c.setVisible(true); clients.add(c); }
        pause(1000); List<JFrame> frames = windows();
        if (frames.size()!=3) throw new IllegalStateException("需要三个客户端");
        for (JFrame f : frames) click((JButton) find(f, "连接"));
        long deadline = System.currentTimeMillis()+10000;
        while (frames.stream().anyMatch(f -> !connected(f) || onlineList(f).getModel().getSize()<3) && System.currentTimeMillis()<deadline) pause(100);
        if (frames.stream().anyMatch(f -> onlineList(f).getModel().getSize()<3)) throw new IllegalStateException("在线列表未同步");
        JFrame alice=frames.get(0), bob=frames.get(1), carol=frames.get(2);
        select(alice, "Bob"); clients.get(0).sendTextNow("Alice 发给 Bob 的私聊", names(alice, "Bob"));
        pause(700); select(alice, "Bob", "Carol"); clients.get(0).sendTextNow("这是一条真正的群聊消息", names(alice, "Bob", "Carol"));
        pause(700);
        clients.get(0).sendFileNow(OUT.resolve("sample-image.png").toAbsolutePath(), names(alice, "Bob", "Carol"), "IMAGE");
        deadline = System.currentTimeMillis()+10000;
        while (!(received("sample-image.png") && chatContains(bob,"发来图片")) && System.currentTimeMillis()<deadline) pause(100);
        clients.get(0).sendFileNow(OUT.resolve("sample-file.bin").toAbsolutePath(), names(alice, "Bob", "Carol"), "FILE");
        deadline = System.currentTimeMillis()+5000; JDialog progress = null;
        while ((progress=progressDialog())==null && System.currentTimeMillis()<deadline) pause(50);
        if (progress != null) { pause(650); capture(progress, "transfer-progress.png"); }
        deadline = System.currentTimeMillis()+15000;
        while (!received("sample-file.bin") && System.currentTimeMillis()<deadline) pause(100);
        if (!received("sample-file.bin")) throw new IllegalStateException("文件未在超时前到达");
        pause(700);
        capture(alice,"chat-alice.png"); capture(bob,"chat-bob.png"); capture(carol,"chat-carol.png");
        SwingUtilities.invokeAndWait(clients.get(2)::disconnect); pause(1000);
        capture(alice,"chat-after-leave.png");
        System.out.println("CHAT GUI CAPTURE DONE output=" + OUT.toAbsolutePath());
        System.exit(0);
    }
}
