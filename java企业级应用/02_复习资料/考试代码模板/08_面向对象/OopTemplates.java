/**
 * 文件：OopTemplates.java
 * 模块：08 面向对象
 * 适用题型：封装类设计、构造方法/重载、继承与多态、抽象类、接口、
 *           toString/equals/hashCode、static 计数、枚举、record、Comparator 排序。
 * 编译：javac -encoding UTF-8 OopTemplates.java
 * 运行：java OopTemplates
 *
 * 答题套路：
 *   1. 先写「有什么」：字段（private）。
 *   2. 再写「怎么建」：构造方法（校验参数）。
 *   3. 再写「能做什么」：方法（public）。
 *   4. 最后写「怎么比/怎么打印」：equals/hashCode/toString。
 */
public class OopTemplates {

    public static void main(String[] args) {
        System.out.println("=== 1. 继承 + 多态 ===");
        Shape[] shapes = {
                new Circle("圆", 2),
                new Rectangle("矩形", 3, 4)
        };
        for (Shape s : shapes) {
            System.out.printf("%s 面积=%.2f 周长=%.2f%n", s.getName(), s.area(), s.perimeter());
        }

        System.out.println("\n=== 2. 接口 ===");
        Payable[] payables = {
                new Employee("张三", 8000),
                new Freelancer("李四", 120, 50)
        };
        for (Payable p : payables) {
            System.out.println(p.describe() + "，实发 " + p.pay());
        }

        System.out.println("\n=== 3. 封装 + static 计数 ===");
        Student a = new Student("S001", "张三", 90);
        Student b = new Student("S002", "李四", 85);
        System.out.println(a);
        System.out.println(b);
        System.out.println("创建的学生总数: " + Student.getCount());

        System.out.println("\n=== 4. equals 与 hashCode ===");
        Student c = new Student("S001", "张三", 90);
        System.out.println("a.equals(c) = " + a.equals(c));
        System.out.println("a == c      = " + (a == c));
        System.out.println("HashSet 去重后大小 = " + new java.util.HashSet<>(java.util.List.of(a, b, c)).size());

        System.out.println("\n=== 5. 枚举 ===");
        for (Level level : Level.values()) {
            System.out.println(level + " -> code=" + level.getCode() + "，" + level.label());
        }

        System.out.println("\n=== 6. record ===");
        Point p = new Point(3, 4);
        System.out.println(p + "，到原点距离=" + p.distanceToOrigin());

        System.out.println("\n=== 7. Comparator 排序 ===");
        java.util.List<Student> list = new java.util.ArrayList<>(java.util.List.of(
                new Student("S003", "王五", 90),
                new Student("S001", "张三", 95),
                new Student("S002", "李四", 90)
        ));
        list.sort(java.util.Comparator
                .comparingInt(Student::getScore).reversed()
                .thenComparing(Student::getName));
        System.out.println(list);
    }

    // ==================================================================
    // 1. 抽象类 + 继承 + 多态
    // ==================================================================

    /**
     * 【题型】定义抽象父类，子类实现抽象方法，用父类数组统一调用（多态）。
     * 【思路】父类只声明「必须有什么能力」，具体实现交给子类。
     * 【易错】
     *   - 抽象类不能 new，但可以有构造方法供子类调用。
     *   - 含抽象方法的类必须声明 abstract。
     *   - 父类引用只能调用父类中声明过的方法。
     */
    static abstract class Shape {
        private final String name;

        Shape(String name) {
            this.name = name;
        }

        String getName() {
            return name;
        }

        abstract double area();

        abstract double perimeter();

        @Override
        public String toString() {
            return name;
        }
    }

    static class Circle extends Shape {
        private final double radius;

        Circle(String name, double radius) {
            super(name);
            if (radius <= 0) {
                throw new IllegalArgumentException("半径必须大于 0");
            }
            this.radius = radius;
        }

        @Override
        double area() {
            return Math.PI * radius * radius;
        }

        @Override
        double perimeter() {
            return 2 * Math.PI * radius;
        }
    }

    static class Rectangle extends Shape {
        private final double width;
        private final double height;

        Rectangle(String name, double width, double height) {
            super(name);
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("长宽必须大于 0");
            }
            this.width = width;
            this.height = height;
        }

        @Override
        double area() {
            return width * height;
        }

        @Override
        double perimeter() {
            return 2 * (width + height);
        }
    }

    // ==================================================================
    // 2. 接口 + default 方法
    // ==================================================================

    /**
     * 【题型】定义接口，多个不相关的类实现它，用接口数组统一处理。
     * 【思路】接口只描述「能做什么」，不关心「是什么」。
     * 【易错】
     *   - 接口字段隐含 public static final。
     *   - 实现类必须重写所有抽象方法，否则要声明为 abstract。
     *   - 两个接口有同名 default 方法时，实现类必须重写。
     */
    interface Payable {
        double pay();

        default String describe() {
            return "应付金额";
        }
    }

    static class Employee implements Payable {
        private final String name;
        private final double salary;

        Employee(String name, double salary) {
            this.name = name;
            this.salary = salary;
        }

        @Override
        public double pay() {
            return salary;
        }

        @Override
        public String describe() {
            return "员工 " + name;
        }
    }

    static class Freelancer implements Payable {
        private final String name;
        private final int hours;
        private final double rate;

        Freelancer(String name, int hours, double rate) {
            this.name = name;
            this.hours = hours;
            this.rate = rate;
        }

        @Override
        public double pay() {
            return hours * rate;
        }

        @Override
        public String describe() {
            return "自由职业者 " + name;
        }
    }

    // ==================================================================
    // 3. 封装 + 构造方法 + static 计数 + equals/hashCode
    // ==================================================================

    /**
     * 【题型】设计一个封装良好的学生类。
     * 【思路】
     *   1. 字段全部 private final（或 private + setter 带校验）。
     *   2. 构造方法里校验参数。
     *   3. 只提供 getter，不提供修改关键身份的 setter。
     *   4. 重写 toString / equals / hashCode。
     * 【易错】
     *   - 只重写 equals 不重写 hashCode，HashSet/HashMap 会失效。
     *   - equals 里用 == 比较 String 字段，应该用 Objects.equals。
     *   - 静态计数器属于类，不属于某个对象。
     */
    static class Student {
        private static int count = 0;

        private final String id;
        private final String name;
        private final int score;

        Student(String id, String name, int score) {
            if (id == null || id.isEmpty()) {
                throw new IllegalArgumentException("学号不能为空");
            }
            if (score < 0 || score > 100) {
                throw new IllegalArgumentException("成绩必须在 0~100");
            }
            this.id = id;
            this.name = name;
            this.score = score;
            count++;
        }

        String getId() {
            return id;
        }

        String getName() {
            return name;
        }

        int getScore() {
            return score;
        }

        static int getCount() {
            return count;
        }

        @Override
        public String toString() {
            return "Student{id='" + id + "', name='" + name + "', score=" + score + "}";
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Student other)) {
                return false;
            }
            return id.equals(other.id);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(id);
        }
    }

    // ==================================================================
    // 4. 枚举
    // ==================================================================

    /**
     * 【题型】定义带字段和方法的枚举。
     * 【思路】枚举常量写在最前面，构造器隐含 private，可以有字段和方法。
     * 【易错】
     *   - 枚举不能再继承别的类（已经隐式继承 java.lang.Enum）。
     *   - 比较枚举用 == 即可，不需要 equals。
     */
    enum Level {
        LOW(1), MEDIUM(2), HIGH(3);

        private final int code;

        Level(int code) {
            this.code = code;
        }

        int getCode() {
            return code;
        }

        String label() {
            switch (this) {
                case LOW:
                    return "低";
                case MEDIUM:
                    return "中";
                case HIGH:
                    return "高";
                default:
                    return "未知";
            }
        }
    }

    // ==================================================================
    // 5. record
    // ==================================================================

    /**
     * 【题型】用 record 定义不可变数据载体。
     * 【思路】编译器自动生成 private final 字段、全参构造、访问器、equals、hashCode、toString。
     * 【易错】
     *   - record 不能继承其他类，也不能被继承。
     *   - 访问器是 x()，不是 getX()。
     *   - 需要校验时用紧凑构造器，不写参数列表。
     */
    record Point(int x, int y) {
        Point {
            if (x < 0 || y < 0) {
                throw new IllegalArgumentException("坐标不能为负");
            }
        }

        double distanceToOrigin() {
            return Math.sqrt(x * x + y * y);
        }
    }
}
