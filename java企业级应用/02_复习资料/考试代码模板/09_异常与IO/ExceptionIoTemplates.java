/**
 * 文件：ExceptionIoTemplates.java
 * 模块：09 异常处理与文件 IO
 * 适用题型：try-catch-finally、自定义异常、异常链、try-with-resources、
 *           按行读写文本、字节流复制文件、NIO.2 一行读写、对象序列化。
 * 编译：javac -encoding UTF-8 ExceptionIoTemplates.java
 * 运行：java ExceptionIoTemplates
 *
 * 通用套路：
 *   1. 能恢复就恢复，恢复不了就转换后抛出。
 *   2. 资源一律用 try-with-resources，按「后开先关」自动关闭。
 *   3. 文本读写两端显式指定 UTF-8。
 */
public class ExceptionIoTemplates {

    public static void main(String[] args) throws Exception {
        System.out.println("=== 1. 自定义异常 ===");
        try {
            withdraw(1000, 1500);
        } catch (InsufficientBalanceException e) {
            System.out.println("捕获: " + e.getMessage() + "，缺口=" + e.getShortage());
        }

        System.out.println("\n=== 2. 数字解析 ===");
        System.out.println("parseIntSafe(\"123\") = " + parseIntSafe("123"));
        System.out.println("parseIntSafe(\"12a\") = " + parseIntSafe("12a"));

        System.out.println("\n=== 3. finally 与 return ===");
        System.out.println("finallyReturnDemo() = " + finallyReturnDemo());

        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("exam-io");
        java.nio.file.Path txt = dir.resolve("demo.txt");
        java.nio.file.Path copy = dir.resolve("copy.txt");
        java.nio.file.Path bin = dir.resolve("user.dat");

        System.out.println("\n=== 4. 写文本 ===");
        writeText(txt.toString(), "第一行\n第二行\n第三行\n");
        System.out.println("已写入: " + txt);

        System.out.println("\n=== 5. 按行读文本 ===");
        System.out.println("行数 = " + countLines(txt.toString()));
        readLines(txt.toString());

        System.out.println("\n=== 6. 字节流复制 ===");
        copyFile(txt.toString(), copy.toString());
        System.out.println("复制后大小 = " + java.nio.file.Files.size(copy));

        System.out.println("\n=== 7. NIO.2 一行读写 ===");
        java.nio.file.Files.writeString(copy, "NIO 写入的内容", java.nio.charset.StandardCharsets.UTF_8);
        System.out.println(java.nio.file.Files.readString(copy));

        System.out.println("\n=== 8. 序列化 ===");
        User user = new User("张三", "123456", 20);
        serialize(user, bin.toString());
        User restored = deserialize(bin.toString());
        System.out.println("反序列化: " + restored);

        System.out.println("\n=== 9. 清理临时文件 ===");
        java.nio.file.Files.deleteIfExists(txt);
        java.nio.file.Files.deleteIfExists(copy);
        java.nio.file.Files.deleteIfExists(bin);
        java.nio.file.Files.deleteIfExists(dir);
        System.out.println("已清理");
    }

    // ==================================================================
    // 1. 自定义异常 + 异常链
    // ==================================================================

    /**
     * 【题型】自定义业务异常，携带额外信息。
     * 【思路】继承 RuntimeException（非受检，不污染方法签名）或 Exception（受检）。
     * 【易错】
     *   - 继承 Exception 后，调用方必须 try-catch 或 throws。
     *   - 只传 message 不传 cause，会丢失根因；需要时用带 cause 的构造器。
     */
    static class InsufficientBalanceException extends RuntimeException {
        private final double shortage;

        InsufficientBalanceException(String message, double shortage) {
            super(message);
            this.shortage = shortage;
        }

        double getShortage() {
            return shortage;
        }
    }

    /**
     * 【题型】取款：余额不足时抛出自定义异常。
     * 【思路】先校验参数，再校验业务条件，最后执行。
     * 【易错】
     *   - 异常信息要写清楚「差多少」，方便定位。
     *   - 不要用返回 -1 表示失败，调用方容易忘记判断。
     */
    static void withdraw(double balance, double amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("取款金额必须大于 0");
        }
        if (amount > balance) {
            throw new InsufficientBalanceException("余额不足", amount - balance);
        }
        System.out.println("取款成功，剩余 " + (balance - amount));
    }

    /**
     * 【题型】把字符串转成整数，失败返回默认值。
     * 【思路】catch NumberFormatException，不要 catch Exception 一把抓。
     * 【易错】null 会抛 NullPointerException，不是 NumberFormatException，要单独判断。
     */
    static int parseIntSafe(String s) {
        if (s == null) {
            return 0;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * 【题型】finally 与 return 的执行顺序。
     * 【思路】finally 在 return 之前执行；finally 里的 return 会覆盖 try 的返回值。
     * 【易错】不要在 finally 里写 return，会吞掉异常或覆盖结果。
     */
    static int finallyReturnDemo() {
        try {
            return 1;
        } finally {
            System.out.println("finally 执行了");
        }
    }

    // ==================================================================
    // 2. 文本读写（字符流 + try-with-resources）
    // ==================================================================

    /**
     * 【题型】按行读取文本文件并打印。
     * 【思路】Files.newBufferedReader 指定 UTF-8，readLine 到 null 为止。
     * 【步骤】
     *   1. try-with-resources 打开 BufferedReader。
     *   2. while ((line = br.readLine()) != null) 处理每一行。
     * 【易错】
     *   - readLine() 到末尾返回 null，空行返回 ""，两者不一样。
     *   - 不指定编码，换平台可能乱码。
     * 【复杂度】O(n)。
     */
    static void readLines(String path) throws java.io.IOException {
        try (java.io.BufferedReader br = java.nio.file.Files.newBufferedReader(
                java.nio.file.Path.of(path), java.nio.charset.StandardCharsets.UTF_8)) {
            String line;
            int no = 1;
            while ((line = br.readLine()) != null) {
                System.out.println(no++ + ": " + line);
            }
        }
    }

    /**
     * 【题型】统计文本文件行数。
     * 【思路】同上，只是不打印，计数器累加。
     * 【易错】最后一行没有换行符也要算一行，readLine 会正常返回。
     */
    static int countLines(String path) throws java.io.IOException {
        int count = 0;
        try (java.io.BufferedReader br = java.nio.file.Files.newBufferedReader(
                java.nio.file.Path.of(path), java.nio.charset.StandardCharsets.UTF_8)) {
            while (br.readLine() != null) {
                count++;
            }
        }
        return count;
    }

    /**
     * 【题型】把字符串写入文本文件。
     * 【思路】Files.newBufferedWriter 指定 UTF-8，write 后自动关闭。
     * 【易错】
     *   - 默认是覆盖模式；要追加需传 StandardOpenOption.APPEND。
     *   - 不关闭流，缓冲区的内容可能没落盘。
     */
    static void writeText(String path, String content) throws java.io.IOException {
        try (java.io.BufferedWriter bw = java.nio.file.Files.newBufferedWriter(
                java.nio.file.Path.of(path), java.nio.charset.StandardCharsets.UTF_8)) {
            bw.write(content);
        }
    }

    // ==================================================================
    // 3. 字节流复制文件
    // ==================================================================

    /**
     * 【题型】用字节流复制任意文件（图片、音频、文本都行）。
     * 【思路】边读边写，用 byte[] 缓冲区，read 返回 -1 表示读完。
     * 【步骤】
     *   1. try-with-resources 打开输入流和输出流。
     *   2. while ((n = in.read(buf)) != -1) out.write(buf, 0, n)。
     * 【易错】
     *   - 写成 out.write(buf) 会把缓冲区末尾的无效字节也写进去。
     *   - 文本复制也可以用字节流，但涉及编码转换时必须用字符流。
     * 【复杂度】O(n)。
     */
    static void copyFile(String src, String dest) throws java.io.IOException {
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(java.nio.file.Path.of(src));
             java.io.OutputStream out = java.nio.file.Files.newOutputStream(java.nio.file.Path.of(dest))) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
        }
    }

    // ==================================================================
    // 4. 序列化
    // ==================================================================

    /**
     * 【题型】把对象写入文件（序列化）。
     * 【思路】类实现 Serializable，用 ObjectOutputStream.writeObject。
     * 【易错】
     *   - 没有实现 Serializable 会抛 NotSerializableException。
     *   - static 和 transient 字段不会被序列化。
     *   - serialVersionUID 不一致会导致反序列化失败。
     */
    static void serialize(User user, String path) throws java.io.IOException {
        try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(
                java.nio.file.Files.newOutputStream(java.nio.file.Path.of(path)))) {
            out.writeObject(user);
        }
    }

    /**
     * 【题型】从文件恢复对象（反序列化）。
     * 【思路】ObjectInputStream.readObject，需要强转。
     * 【易错】readObject 抛 ClassNotFoundException，方法要一并声明。
     */
    static User deserialize(String path) throws java.io.IOException, ClassNotFoundException {
        try (java.io.ObjectInputStream in = new java.io.ObjectInputStream(
                java.nio.file.Files.newInputStream(java.nio.file.Path.of(path)))) {
            return (User) in.readObject();
        }
    }

    /**
     * 可序列化的用户类。
     * transient 的 password 不会被写入文件，反序列化后是 null。
     */
    static class User implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        private final String name;
        private final transient String password;
        private final int age;

        User(String name, String password, int age) {
            this.name = name;
            this.password = password;
            this.age = age;
        }

        @Override
        public String toString() {
            return "User{name='" + name + "', password=" + password + ", age=" + age + "}";
        }
    }
}
