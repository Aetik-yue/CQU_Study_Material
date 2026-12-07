/**
 * 文件：BasicsSyntax.java
 * 模块：01 基础语法
 * 适用题型：写出基本类型/范围、类型转换结果、运算符表达式求值、switch 分支、
 *           值传递判断、简单输入输出模板。
 * 编译：javac -encoding UTF-8 BasicsSyntax.java
 * 运行：java BasicsSyntax
 *
 * 使用说明：
 *   考试时只需要抄「方法 + 注释里的步骤」，main 只是演示，不必抄。
 *   所有方法都是 static，方便直接调用。
 */
public class BasicsSyntax {

    public static void main(String[] args) {
        System.out.println("=== 1. 八种基本类型 ===");
        demoPrimitiveTypes();

        System.out.println("\n=== 2. 类型转换 ===");
        demoTypeConversion();

        System.out.println("\n=== 3. 运算符 ===");
        demoOperators();

        System.out.println("\n=== 4. switch 分支 ===");
        System.out.println("day=5 -> " + dayType(5));
        System.out.println("day=6 -> " + dayType(6));

        System.out.println("\n=== 5. 成绩等级（阶梯 if） ===");
        System.out.println("score=86 -> " + grade(86));

        System.out.println("\n=== 6. 值传递 ===");
        int a = 1, b = 2;
        swapWrong(a, b);
        System.out.println("swapWrong 之后：a=" + a + ", b=" + b); // 仍是 1,2
        int[] arr = {1, 2};
        swapArray(arr);
        System.out.println("swapArray 之后：arr[0]=" + arr[0] + ", arr[1]=" + arr[1]); // 2,1

        System.out.println("\n=== 7. var 局部类型推断 ===");
        demoVar();
    }

    /**
     * 【题型】列出 8 种基本类型、位宽、范围、默认值；判断溢出结果。
     * 【思路】按「整数 4 种 + 浮点 2 种 + 字符 1 种 + 布尔 1 种」分组记忆。
     * 【步骤】
     *   1. 整数：byte(8) / short(16) / int(32) / long(64)，范围是 -2^(n-1) ~ 2^(n-1)-1。
     *   2. 浮点：float(32) / double(64)，遵循 IEEE 754，默认 double。
     *   3. char 是 16 位无符号整数，范围 0~65535；boolean 只有 true/false。
     *   4. 成员变量有默认值（0 / 0.0 / '\u0000' / false），局部变量必须先赋值。
     * 【易错】
     *   - 整数字面量默认 int，超过 int 范围必须加 L。
     *   - 浮点字面量默认 double，float 必须加 F。
     *   - 整数溢出不会报错，会静默回绕（最大值 + 1 = 最小值）。
     * 【复杂度】O(1)。
     */
    static void demoPrimitiveTypes() {
        byte b = 127;                       // 8 位，-128 ~ 127
        short s = 32767;                    // 16 位
        int i = Integer.MAX_VALUE;          // 32 位
        long l = 9_223_372_036_854_775_807L;// 64 位，字面量必须加 L
        float f = 3.14F;                    // 32 位，必须加 F
        double d = 3.1415926;               // 64 位，默认浮点类型
        char c = '中';                       // 16 位 Unicode
        boolean flag = true;                // 只有 true / false

        System.out.println("byte=" + b + ", short=" + s + ", int=" + i);
        System.out.println("long=" + l + ", float=" + f + ", double=" + d);
        System.out.println("char=" + c + "（码点 " + (int) c + "）, boolean=" + flag);
        System.out.println("int 最大值 + 1 = " + (i + 1)); // 溢出回绕为最小值
    }

    /**
     * 【题型】给出类型转换后的结果；判断哪一行编译错误。
     * 【思路】小转大自动（宽化），大转小强制（窄化）；byte/short/char 运算先升 int。
     * 【步骤】
     *   1. 自动转换链：byte → short → int → long → float → double，char → int。
     *   2. 强制转换：在值前加 (目标类型)，可能截断、溢出。
     *   3. 扩展赋值（+=）隐含强制转换，等价于 x = (byte)(x + 5)。
     * 【易错】
     *   - `byte x = 10; x = x + 5;` 编译错误，因为右边是 int。
     *   - `byte x = 10; x += 5;` 正确。
     *   - boolean 不能和任何数值类型互转。
     * 【复杂度】O(1)。
     */
    static void demoTypeConversion() {
        int big = 300;
        byte small = (byte) big;            // 300 超出 byte，按位截断得 44
        char ch = 'A';
        int code = ch;                      // 自动转换，65
        double d = 3;                       // int → double，自动
        int truncated = (int) 3.99;         // 强制转换，直接砍掉小数，得 3

        byte x = 10;
        x += 5;                             // 等价于 x = (byte)(x + 5)，编译通过

        System.out.println("(byte)300 = " + small);
        System.out.println("'A' -> int = " + code);
        System.out.println("(int)3.99 = " + truncated);
        System.out.println("byte x += 5 -> " + x);
    }

    /**
     * 【题型】表达式求值：整数除法、取模、自增自减、短路、位运算、三元。
     * 【思路】先定类型（int 还是 double），再定顺序（优先级 + 结合性）。
     * 【步骤】
     *   1. 整数除法向零取整：-7 / 2 = -3；取模符号跟被除数：-7 % 2 = -1。
     *   2. 后缀 i++ 先用后加；前缀 ++i 先加后用。
     *   3. && / || 短路：左边能定结果，右边不执行。
     *   4. 三元：(条件) ? 值1 : 值2，两值类型要兼容。
     *   5. 位运算：& 与、| 或、^ 异或、~ 取反、>> 符号右移、>>> 无符号右移。
     * 【易错】
     *   - `1 + 2 + "3"` 得 "33"；`"1" + 2 + 3` 得 "123"（从左到右）。
     *   - `Math.round(-1.5)` 得 -1，不是 -2。
     * 【复杂度】O(1)。
     */
    static void demoOperators() {
        System.out.println("-7 / 2 = " + (-7 / 2));   // -3，向零取整
        System.out.println("-7 % 2 = " + (-7 % 2));   // -1，符号跟被除数

        int i = 5;
        int post = i++;      // post=5，i=6
        int pre = ++i;       // i=7，pre=7
        System.out.println("i++ 后 post=" + post + ", i=" + i + ", ++i 后 pre=" + pre);

        int den = 0;
        boolean safe = (den != 0) && (10 / den > 1); // 左边 false，右边不执行
        System.out.println("短路保护结果 = " + safe);

        System.out.println("10 & 6 = " + (10 & 6));   // 2
        System.out.println("10 | 6 = " + (10 | 6));   // 14
        System.out.println("10 ^ 6 = " + (10 ^ 6));   // 12
        System.out.println("-8 >> 1 = " + (-8 >> 1)); // -4，符号位补 1
        System.out.println("-8 >>> 1 = " + (-8 >>> 1));// 2147483644，高位补 0

        int max = (a() > b()) ? a() : b();
        System.out.println("三元取较大值 = " + max);
    }

    static int a() { return 10; }
    static int b() { return 20; }

    /**
     * 【题型】用 switch 判断星期/月份/等级；说明穿透（fall-through）。
     * 【思路】经典 switch 靠 break 跳出；漏写 break 会继续执行下一个 case。
     * 【步骤】
     *   1. 计算 expression 的值。
     *   2. 从上到下匹配 case，匹配成功开始执行。
     *   3. 遇到 break 跳出；没有 break 就穿透。
     *   4. 都不匹配执行 default。
     * 【易错】
     *   - case 后面必须是常量，不能是变量。
     *   - JDK 14+ 可用箭头语法 `case 1, 2 -> ...`，不会穿透。
     * 【复杂度】O(1)。
     */
    static String dayType(int day) {
        switch (day) {
            case 1:
            case 2:
            case 3:
            case 4:
            case 5:
                return "工作日";
            case 6:
            case 7:
                return "周末";
            default:
                return "非法日期";
        }
    }

    /**
     * 【题型】成绩等级判定；说明阶梯 if 的顺序为什么不能颠倒。
     * 【思路】从最严格的条件往下写，第一个为真的分支执行，其余跳过。
     * 【步骤】
     *   1. 先判 >= 90，再判 >= 80，依次往下。
     *   2. 最后用 else 兜底。
     * 【易错】如果把 >= 60 写在最上面，86 分会被先命中，后面的 90/80 永远进不去。
     * 【复杂度】O(1)。
     */
    static char grade(int score) {
        if (score < 0 || score > 100) {
            throw new IllegalArgumentException("成绩必须在 0~100");
        }
        if (score >= 90) {
            return 'A';
        } else if (score >= 80) {
            return 'B';
        } else if (score >= 70) {
            return 'C';
        } else if (score >= 60) {
            return 'D';
        } else {
            return 'E';
        }
    }

    /**
     * 【题型】判断「方法里交换两个数，调用方能不能看到」。
     * 【思路】Java 只有值传递，基本类型传的是数值副本。
     * 【步骤】方法内交换的只是副本，方法结束副本销毁，原变量不变。
     * 【易错】想让交换生效，要么返回数组/对象，要么直接操作数组元素/对象字段。
     * 【复杂度】O(1)。
     */
    static void swapWrong(int x, int y) {
        int t = x;
        x = y;
        y = t;
    }

    /**
     * 【题型】通过数组/对象在方法内修改内容，调用方能否看到。
     * 【思路】引用类型传的是地址副本，副本和原引用指向同一个对象。
     * 【步骤】方法内改 arr[0]、arr[1]，改的是堆上的同一个数组。
     * 【易错】如果在方法内写 `arr = new int[]{...}`，只改了副本的指向，调用方看不到。
     * 【复杂度】O(1)。
     */
    static void swapArray(int[] arr) {
        int t = arr[0];
        arr[0] = arr[1];
        arr[1] = t;
    }

    /**
     * 【题型】局部变量类型推断；判断 var 的使用限制。
     * 【思路】var 是编译期静态推断，不是动态类型。
     * 【步骤】
     *   1. 声明时必须初始化。
     *   2. 类型一旦确定不能改。
     *   3. 只能用于局部变量，不能用于成员变量、方法参数、返回值。
     * 【易错】`var x;` 编译错误；`var x = 1; x = "a";` 编译错误。
     * 【复杂度】O(1)。
     */
    static void demoVar() {
        var age = 18;                       // 推断为 int
        var name = "张三";                   // 推断为 String
        var list = new java.util.ArrayList<String>(); // 推断为 ArrayList<String>
        list.add(name);
        System.out.println("age=" + age + ", name=" + name + ", list=" + list);
    }

    /**
     * 【题型】控制台输入模板（Scanner）。
     * 【思路】nextInt() 读整数，nextLine() 读整行；两者混用要吃掉换行。
     * 【步骤】
     *   1. 创建 Scanner(System.in)。
     *   2. 先用 hasNextInt() 判断，再 nextInt() 读取。
     *   3. 读完数字后多调一次 nextLine()，吃掉残留的换行符。
     * 【易错】nextInt() 后直接 nextLine() 会读到空串。
     * 【复杂度】O(1)。
     */
    static void scannerTemplate() {
        java.util.Scanner sc = new java.util.Scanner(System.in);
        System.out.print("请输入一个整数：");
        if (sc.hasNextInt()) {
            int n = sc.nextInt();
            sc.nextLine();                  // 吃掉换行符
            System.out.println("你输入的是 " + n);
        } else {
            System.out.println("输入不是整数");
        }
        sc.close();
    }
}
