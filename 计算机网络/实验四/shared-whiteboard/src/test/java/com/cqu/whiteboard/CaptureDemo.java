package com.cqu.whiteboard;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;

/** 通过 Swing 事件操作真实客户端并导出组件截图，避免桌面窗口遮挡。 */
public class CaptureDemo {
    static final Path OUT = Path.of("evidence");
    static void pause(long ms) throws Exception { Thread.sleep(ms); }
    static List<JFrame> windows() {
        List<JFrame> result = new ArrayList<>();
        for (Window w : Window.getWindows()) if (w instanceof JFrame f && f.isShowing()
                && f.getTitle().startsWith("共享白板系统")) result.add(f);
        result.sort(Comparator.comparing(f -> f.getTitle()));
        return result;
    }
    static Component find(Component root, String text) {
        if (root instanceof AbstractButton b && text.equals(b.getText())) return b;
        if (root instanceof Container c) for (Component child : c.getComponents()) {
            Component found = find(child, text); if (found != null) return found;
        }
        return null;
    }
    static JPanel board(JFrame frame) {
        for (Component c : walk(frame)) if (c.getClass().getSimpleName().equals("BoardPanel")) return (JPanel) c;
        throw new IllegalStateException("未找到画板");
    }
    static List<Component> walk(Component root) {
        List<Component> result = new ArrayList<>(); result.add(root);
        if (root instanceof Container c) for (Component child : c.getComponents()) result.addAll(walk(child));
        return result;
    }
    static void click(AbstractButton button) throws Exception {
        SwingUtilities.invokeAndWait(button::doClick); pause(400);
    }
    static void mouse(JPanel board, int id, int x, int y) throws Exception {
        SwingUtilities.invokeAndWait(() -> board.dispatchEvent(new MouseEvent(board, id, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1)));
    }
    static void drag(JPanel board, int x1, int y1, int x2, int y2) throws Exception {
        mouse(board, MouseEvent.MOUSE_PRESSED, x1, y1);
        for (int i=1;i<=12;i++) { mouse(board, MouseEvent.MOUSE_DRAGGED, x1+(x2-x1)*i/12, y1+(y2-y1)*i/12); pause(20); }
        mouse(board, MouseEvent.MOUSE_RELEASED, x2, y2); pause(500);
    }
    static void addText(JPanel board, String text) throws Exception {
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try { mouse(board, MouseEvent.MOUSE_PRESSED, 90, 310); mouse(board, MouseEvent.MOUSE_RELEASED, 90, 310); }
            catch (Throwable ex) { error.set(ex); }
        });
        worker.start();
        JTextField field = null;
        long deadline = System.currentTimeMillis()+5000;
        while (field == null && System.currentTimeMillis()<deadline) {
            for (Window w : Window.getWindows()) if (w instanceof JDialog dialog && dialog.isShowing()) {
                for (Component c : walk(dialog)) if (c instanceof JTextField tf && tf.isShowing()) { field = tf; break; }
            }
            pause(100);
        }
        if (field == null) throw new IllegalStateException("文字输入对话框未出现");
        JTextField target = field;
        SwingUtilities.invokeAndWait(() -> { target.setText(text); find(target.getTopLevelAncestor(), "确定").requestFocusInWindow(); });
        click((AbstractButton) find(target.getTopLevelAncestor(), "确定"));
        worker.join(5000); if (error.get()!=null) throw new IllegalStateException(error.get());
        pause(600);
    }
    static void capture(JFrame f, String name) throws Exception {
        BufferedImage image = new BufferedImage(f.getWidth(), f.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, image.getWidth(), image.getHeight());
        f.printAll(g); g.dispose();
        ImageIO.write(image, "png", OUT.resolve(name).toFile());
    }
    static boolean connected(JFrame f) {
        for (Component c : walk(f)) if (c instanceof JLabel label && label.getText().startsWith("已连接")) return true;
        return false;
    }
    public static void main(String[] args) throws Exception {
        List<WhiteboardClient> created = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            WhiteboardClient client = new WhiteboardClient("127.0.0.1", "Client" + i);
            client.setVisible(true); created.add(client);
        }
        pause(1000);
        List<JFrame> clients = windows();
        if (clients.size()!=3) throw new IllegalStateException("需要三个客户端窗口");
        for (JFrame client : clients) click((AbstractButton) find(client, "连接"));
        long deadline = System.currentTimeMillis()+10000;
        while (clients.stream().anyMatch(f -> !connected(f)) && System.currentTimeMillis()<deadline) pause(100);
        if (clients.stream().anyMatch(f -> !connected(f))) throw new IllegalStateException("客户端连接失败");
        JFrame alice=clients.get(0), bob=clients.get(1), carol=clients.get(2);
        click((AbstractButton) find(alice,"发起共享")); pause(700);
        JPanel a = board(alice);
        drag(a,80,90,220,160);
        click((AbstractButton) find(alice,"矩形")); drag(a,80,190,230,270);
        click((AbstractButton) find(alice,"椭圆")); drag(a,270,90,410,190);
        click((AbstractButton) find(alice,"文字")); addText(a, "应用层 Socket 通信");
        pause(900);
        capture(alice,"client-alice.png"); capture(bob,"client-bob.png"); capture(carol,"client-carol.png");
        WhiteboardClient lateClient = new WhiteboardClient("127.0.0.1", "Late");
        lateClient.setVisible(true); pause(800);
        JFrame lateFrame = windows().stream().filter(f -> f.getTitle().contains("Late")).findFirst().orElseThrow();
        click((AbstractButton) find(lateFrame, "连接"));
        deadline = System.currentTimeMillis()+8000;
        while (!connected(lateFrame) && System.currentTimeMillis()<deadline) pause(100);
        pause(900); capture(lateFrame,"client-late-join.png");
        SwingUtilities.invokeAndWait(lateClient::disconnect); pause(1500);
        capture(alice,"client-after-leave.png");
        click((AbstractButton) find(bob,"取消共享")); pause(600);
        capture(bob,"client-cancelled.png");
        System.out.println("GUI CAPTURE DONE windows=3 output=" + OUT.toAbsolutePath());
        System.exit(0);
    }
}
