/**
 * 文件：JdbcTemplateDemo.java
 * 模块：10 JDBC
 * 适用题型：JDBC 六步走、PreparedStatement 增删改查、ResultSet 映射、
 *           事务提交与回滚、DAO 模板。
 * 编译：javac -encoding UTF-8 JdbcTemplateDemo.java
 * 运行：java JdbcTemplateDemo
 *
 * 运行前提：
 *   1. classpath 上有数据库驱动 jar（如 mysql-connector-j）。
 *   2. 数据库已建库建表，下面的 URL / 用户名 / 密码改成你的环境。
 *   3. 没有环境也不会编译失败；运行时会在控制台提示连接失败。
 *
 * 六步走（背下来）：
 *   1 加载驱动 -> 2 获取连接 -> 3 创建 Statement -> 4 执行 SQL
 *   -> 5 处理结果集 -> 6 关闭资源（逆序）
 */
public class JdbcTemplateDemo {

    // 改成你自己的数据库配置
    private static final String URL =
            "jdbc:mysql://localhost:3306/school?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8";
    private static final String USER = "root";
    private static final String PASSWORD = "123456";

    public static void main(String[] args) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver"); // JDBC 4.0 后可省略，这里保留以兼容老环境
        } catch (ClassNotFoundException e) {
            System.out.println("未找到 MySQL 驱动 jar，请把驱动加入 classpath");
        }

        try {
            System.out.println("=== 1. 查询全部 ===");
            for (Student s : queryAll()) {
                System.out.println(s);
            }

            System.out.println("\n=== 2. 按 id 查询 ===");
            System.out.println(queryById(1));

            System.out.println("\n=== 3. 新增 ===");
            int newId = insert(new Student(0, "赵六", 88));
            System.out.println("新增 id = " + newId);

            System.out.println("\n=== 4. 修改 ===");
            System.out.println("影响行数 = " + updateScore(newId, 95));

            System.out.println("\n=== 5. 删除 ===");
            System.out.println("影响行数 = " + delete(newId));
        } catch (java.sql.SQLException e) {
            System.out.println("数据库操作失败：" + e.getMessage());
            System.out.println("请检查：驱动 jar、URL、用户名密码、数据库服务是否启动。");
        }
    }

    // ==================================================================
    // 查询全部
    // ==================================================================

    /**
     * 【题型】查询整张表并映射成对象列表。
     * 【思路】六步走 + while(rs.next()) 逐行映射。
     * 【步骤】
     *   1. try-with-resources 获取 Connection。
     *   2. prepareStatement 创建预编译语句。
     *   3. executeQuery 得到 ResultSet。
     *   4. 遍历结果集，用列名取值封装对象。
     * 【易错】
     *   - 取值用列名，不要用下标（下标从 1 开始，加列就错位）。
     *   - ResultSet、Statement、Connection 都要关闭，try-with-resources 会逆序关闭。
     * 【复杂度】O(n)，n 为结果行数。
     */
    static java.util.List<Student> queryAll() throws java.sql.SQLException {
        String sql = "SELECT id, name, score FROM student ORDER BY id";
        java.util.List<Student> list = new java.util.ArrayList<>();

        try (java.sql.Connection conn = java.sql.DriverManager.getConnection(URL, USER, PASSWORD);
             java.sql.PreparedStatement ps = conn.prepareStatement(sql);
             java.sql.ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(new Student(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getDouble("score")));
            }
        }
        return list;
    }

    // ==================================================================
    // 按主键查询
    // ==================================================================

    /**
     * 【题型】按主键查询单条记录。
     * 【思路】用 ? 占位符，setInt 设参，查询结果最多一行。
     * 【易错】
     *   - 用 if (rs.next()) 而不是 while，语义更清楚。
     *   - 查不到返回 null，调用方要判空。
     */
    static Student queryById(int id) throws java.sql.SQLException {
        String sql = "SELECT id, name, score FROM student WHERE id = ?";

        try (java.sql.Connection conn = java.sql.DriverManager.getConnection(URL, USER, PASSWORD);
             java.sql.PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Student(
                            rs.getInt("id"),
                            rs.getString("name"),
                            rs.getDouble("score"));
                }
            }
        }
        return null;
    }

    // ==================================================================
    // 新增
    // ==================================================================

    /**
     * 【题型】插入一条记录并返回自增主键。
     * 【思路】executeUpdate 返回影响行数；需要主键时用 RETURN_GENERATED_KEYS。
     * 【易错】
     *   - INSERT 用 executeUpdate，不是 executeQuery。
     *   - 自增主键要从 getGeneratedKeys() 取，不是自己猜。
     */
    static int insert(Student student) throws java.sql.SQLException {
        String sql = "INSERT INTO student(name, score) VALUES (?, ?)";

        try (java.sql.Connection conn = java.sql.DriverManager.getConnection(URL, USER, PASSWORD);
             java.sql.PreparedStatement ps = conn.prepareStatement(
                     sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, student.getName());
            ps.setDouble(2, student.getScore());
            ps.executeUpdate();

            try (java.sql.ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }
        return -1;
    }

    // ==================================================================
    // 修改
    // ==================================================================

    /**
     * 【题型】按主键更新字段。
     * 【思路】UPDATE ... WHERE id = ?，返回影响行数。
     * 【易错】忘记写 WHERE 会更新全表，考试时一定要检查。
     */
    static int updateScore(int id, double score) throws java.sql.SQLException {
        String sql = "UPDATE student SET score = ? WHERE id = ?";

        try (java.sql.Connection conn = java.sql.DriverManager.getConnection(URL, USER, PASSWORD);
             java.sql.PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setDouble(1, score);
            ps.setInt(2, id);
            return ps.executeUpdate();
        }
    }

    // ==================================================================
    // 删除
    // ==================================================================

    /**
     * 【题型】按主键删除。
     * 【思路】DELETE FROM ... WHERE id = ?，返回影响行数。
     * 【易错】同样不能漏 WHERE。
     */
    static int delete(int id) throws java.sql.SQLException {
        String sql = "DELETE FROM student WHERE id = ?";

        try (java.sql.Connection conn = java.sql.DriverManager.getConnection(URL, USER, PASSWORD);
             java.sql.PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            return ps.executeUpdate();
        }
    }

    // ==================================================================
    // 事务
    // ==================================================================

    /**
     * 【题型】转账：两条 UPDATE 必须同时成功或同时失败。
     * 【思路】关闭自动提交，两条 SQL 用同一个 Connection，成功 commit，异常 rollback。
     * 【步骤】
     *   1. conn.setAutoCommit(false)。
     *   2. 执行扣款、加款。
     *   3. conn.commit()。
     *   4. catch 中 conn.rollback() 并继续抛出。
     *   5. finally 恢复 autoCommit 并关闭连接。
     * 【易错】
     *   - 两条 SQL 用了两个不同的 Connection，事务管不住。
     *   - 吞掉异常不 rollback，数据会一半成功一半失败。
     *   - 连接池复用时，关闭前要恢复 autoCommit(true)。
     */
    static void transfer(int fromId, int toId, double amount) throws java.sql.SQLException {
        java.sql.Connection conn = null;
        try {
            conn = java.sql.DriverManager.getConnection(URL, USER, PASSWORD);
            conn.setAutoCommit(false);

            addScore(conn, fromId, -amount);
            addScore(conn, toId, amount);

            conn.commit();
        } catch (java.sql.SQLException e) {
            if (conn != null) {
                conn.rollback();
            }
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    /** 事务内部复用同一个 Connection，不能自己再 getConnection。 */
    private static void addScore(java.sql.Connection conn, int id, double delta)
            throws java.sql.SQLException {
        String sql = "UPDATE student SET score = score + ? WHERE id = ?";
        try (java.sql.PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, delta);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    // ==================================================================
    // 实体类
    // ==================================================================

    /** 对应 student 表的一行记录。 */
    static class Student {
        private final int id;
        private final String name;
        private final double score;

        Student(int id, String name, double score) {
            this.id = id;
            this.name = name;
            this.score = score;
        }

        int getId() {
            return id;
        }

        String getName() {
            return name;
        }

        double getScore() {
            return score;
        }

        @Override
        public String toString() {
            return "Student{id=" + id + ", name='" + name + "', score=" + score + "}";
        }
    }
}
