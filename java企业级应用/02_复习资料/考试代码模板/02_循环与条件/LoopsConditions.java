/**
 * 文件：LoopsConditions.java
 * 模块：02 循环与条件判断
 * 适用题型：九九乘法表、素数、水仙花数、斐波那契、整数逆序、最大公约数、
 *           图形打印、完数、进制转换、闰年判断。
 * 编译：javac -encoding UTF-8 LoopsConditions.java
 * 运行：java LoopsConditions
 *
 * 通用套路：
 *   1. 先写循环三要素：初值、条件、更新。
 *   2. 再写循环体：这一轮要做什么。
 *   3. 最后检查边界：0、1、负数、最大值。
 */
public class LoopsConditions {

    public static void main(String[] args) {
        System.out.println("=== 1. 九九乘法表 ===");
        multiplicationTable();

        System.out.println("\n=== 2. 100 以内素数 ===");
        printPrimes(100);

        System.out.println("\n=== 3. 三位水仙花数 ===");
        printNarcissistic();

        System.out.println("\n=== 4. 斐波那契前 15 项 ===");
        printFibonacci(15);

        System.out.println("\n=== 5. 整数逆序 ===");
        System.out.println("reverseInt(12345) = " + reverseInt(12345));
        System.out.println("reverseInt(-1200) = " + reverseInt(-1200));

        System.out.println("\n=== 6. 最大公约数与最小公倍数 ===");
        System.out.println("gcd(18,24) = " + gcd(18, 24));
        System.out.println("lcm(18,24) = " + lcm(18, 24));

        System.out.println("\n=== 7. 图形打印 ===");
        printPyramid(5);

        System.out.println("\n=== 8. 完数 ===");
        printPerfectNumbers(1000);

        System.out.println("\n=== 9. 十进制转二进制 ===");
        System.out.println("10 -> " + toBinary(10));
        System.out.println("0  -> " + toBinary(0));

        System.out.println("\n=== 10. 闰年 ===");
        System.out.println("2024 是闰年？" + isLeapYear(2024));
        System.out.println("1900 是闰年？" + isLeapYear(1900));
        System.out.println("2000 是闰年？" + isLeapYear(2000));

        System.out.println("\n=== 11. break / continue ===");
        breakContinueDemo();
    }

    /**
     * 【题型】打印九九乘法表（嵌套循环）。
     * 【思路】外层控制行 i（1~9），内层控制列 j（1~i），只打印下三角。
     * 【步骤】
     *   1. 外层 for i = 1..9。
     *   2. 内层 for j = 1..i。
     *   3. 输出 j + "*" + i + "=" + (i*j)，用 \t 对齐。
     *   4. 每行结束换行。
     * 【易错】内层条件写成 j <= 9 会打印完整矩形；忘记换行会挤成一行。
     * 【复杂度】时间 O(n²)，空间 O(1)。
     */
    static void multiplicationTable() {
        for (int i = 1; i <= 9; i++) {
            for (int j = 1; j <= i; j++) {
                System.out.print(j + "*" + i + "=" + (i * j) + "\t");
            }
            System.out.println();
        }
    }

    /**
     * 【题型】判断素数 / 输出一定范围内的素数。
     * 【思路】素数只能被 1 和自身整除；只需试除到 sqrt(n)。
     * 【步骤】
     *   1. n < 2 直接返回 false。
     *   2. i 从 2 循环到 i*i <= n。
     *   3. 若能整除，返回 false；循环结束返回 true。
     * 【易错】
     *   - 循环条件写成 i < n 也能对，但效率低。
     *   - 1 不是素数，2 是素数。
     * 【复杂度】时间 O(sqrt n)，空间 O(1)。
     */
    static boolean isPrime(int n) {
        if (n < 2) {
            return false;
        }
        for (int i = 2; i * i <= n; i++) {
            if (n % i == 0) {
                return false;
            }
        }
        return true;
    }

    static void printPrimes(int limit) {
        int count = 0;
        for (int n = 2; n <= limit; n++) {
            if (isPrime(n)) {
                System.out.print(n + " ");
                count++;
            }
        }
        System.out.println("\n共 " + count + " 个素数");
    }

    /**
     * 【题型】求水仙花数（各位数字的立方和等于本身）。
     * 【思路】拆位：n % 10 取个位，n / 10 去掉个位，循环累加幂。
     * 【步骤】
     *   1. 先求位数 digits。
     *   2. 临时变量 temp = n，逐位取 digit，sum += digit^digits。
     *   3. 比较 sum == n。
     * 【易错】
     *   - 直接用 n 拆位，拆完 n 变成 0，后面无法比较，必须用临时变量。
     *   - 三位数固定用 3 次方；通用写法要先求位数。
     * 【复杂度】时间 O(d)，d 为位数；空间 O(1)。
     */
    static boolean isNarcissistic(int n) {
        if (n < 0) {
            return false;
        }
        int digits = String.valueOf(n).length();
        int temp = n;
        long sum = 0;
        while (temp > 0) {
            int digit = temp % 10;
            sum += power(digit, digits);
            temp /= 10;
        }
        return sum == n;
    }

    static long power(int base, int exp) {
        long result = 1;
        for (int i = 0; i < exp; i++) {
            result *= base;
        }
        return result;
    }

    static void printNarcissistic() {
        for (int n = 100; n <= 999; n++) {
            if (isNarcissistic(n)) {
                System.out.print(n + " ");
            }
        }
        System.out.println();
    }

    /**
     * 【题型】求斐波那契数列第 n 项 / 前 n 项。
     * 【思路】f(1)=1, f(2)=1, f(n)=f(n-1)+f(n-2)；用迭代避免重复计算。
     * 【步骤】
     *   1. 处理 n <= 2 的边界。
     *   2. 用 a、b 两个变量滚动：a 是前一项，b 是当前项。
     *   3. 每轮 temp = a + b; a = b; b = temp。
     * 【易错】
     *   - 递归写法的时间复杂度是 O(2^n)，n 稍大就超时。
     *   - 下标从 1 还是 0 开始，题目没说的话在注释里写明。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static long fibonacci(int n) {
        if (n <= 0) {
            return 0;
        }
        if (n <= 2) {
            return 1;
        }
        long a = 1, b = 1;
        for (int i = 3; i <= n; i++) {
            long temp = a + b;
            a = b;
            b = temp;
        }
        return b;
    }

    static void printFibonacci(int n) {
        for (int i = 1; i <= n; i++) {
            System.out.print(fibonacci(i) + " ");
        }
        System.out.println();
    }

    /**
     * 【题型】整数逆序（12345 -> 54321，-1200 -> -21）。
     * 【思路】每次取末位，拼到结果后面：result = result * 10 + digit。
     * 【步骤】
     *   1. 记录符号，负数先转正。
     *   2. while (n != 0) { digit = n % 10; result = result*10 + digit; n /= 10; }
     *   3. 恢复符号。
     * 【易错】
     *   - 用 int 存结果可能溢出，建议用 long。
     *   - 负数直接取模，余数带负号，逻辑会乱，先转正更稳。
     *   - 末尾的 0 会自然消失（1200 -> 21），这是预期行为。
     * 【复杂度】时间 O(d)，空间 O(1)。
     */
    static long reverseInt(int n) {
        long num = Math.abs((long) n);
        long result = 0;
        while (num > 0) {
            result = result * 10 + num % 10;
            num /= 10;
        }
        return n < 0 ? -result : result;
    }

    /**
     * 【题型】求最大公约数（辗转相除法）。
     * 【思路】gcd(a,b) = gcd(b, a % b)，直到 b == 0。
     * 【步骤】
     *   1. 负数先取绝对值。
     *   2. while (b != 0) { r = a % b; a = b; b = r; }
     *   3. 返回 a。
     * 【易错】a、b 顺序无所谓；但 b 不能为 0 时直接取模。
     * 【复杂度】时间 O(log min(a,b))，空间 O(1)。
     */
    static int gcd(int a, int b) {
        a = Math.abs(a);
        b = Math.abs(b);
        while (b != 0) {
            int r = a % b;
            a = b;
            b = r;
        }
        return a;
    }

    /**
     * 【题型】求最小公倍数。
     * 【思路】lcm(a,b) = a / gcd(a,b) * b，先除后乘防止溢出。
     * 【易错】写成 a * b / gcd 可能在中途溢出。
     * 【复杂度】O(log min(a,b))。
     */
    static int lcm(int a, int b) {
        if (a == 0 || b == 0) {
            return 0;
        }
        return Math.abs(a / gcd(a, b) * b);
    }

    /**
     * 【题型】打印金字塔/菱形/三角形。
     * 【思路】外层控制行，内层分两段：先打空格，再打星号。
     * 【步骤】
     *   1. 第 i 行（从 1 开始）有 n-i 个空格。
     *   2. 有 2*i-1 个星号。
     *   3. 每行结束换行。
     * 【易错】空格数写成 i 会打成倒三角；星号数写成 i 会打成直角三角形。
     * 【复杂度】O(n²)。
     */
    static void printPyramid(int n) {
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= n - i; j++) {
                System.out.print(" ");
            }
            for (int j = 1; j <= 2 * i - 1; j++) {
                System.out.print("*");
            }
            System.out.println();
        }
    }

    /**
     * 【题型】判断完数（真因子之和等于本身，如 6 = 1+2+3）。
     * 【思路】从 1 遍历到 n/2，能整除就累加。
     * 【步骤】
     *   1. sum = 0。
     *   2. i 从 1 到 n/2，若 n % i == 0，sum += i。
     *   3. 比较 sum == n。
     * 【易错】
     *   - 因子不能包含 n 本身。
     *   - 1 不是完数。
     * 【复杂度】O(n)。
     */
    static boolean isPerfectNumber(int n) {
        if (n <= 1) {
            return false;
        }
        int sum = 0;
        for (int i = 1; i <= n / 2; i++) {
            if (n % i == 0) {
                sum += i;
            }
        }
        return sum == n;
    }

    static void printPerfectNumbers(int limit) {
        for (int n = 2; n <= limit; n++) {
            if (isPerfectNumber(n)) {
                System.out.print(n + " ");
            }
        }
        System.out.println();
    }

    /**
     * 【题型】十进制转二进制（不用 Integer.toBinaryString）。
     * 【思路】不断除以 2，余数从低位到高位产生，最后反转。
     * 【步骤】
     *   1. n == 0 直接返回 "0"。
     *   2. while (n > 0) { sb.append(n % 2); n /= 2; }
     *   3. sb.reverse().toString()。
     * 【易错】余数是倒序的，必须反转；0 要单独处理，否则返回空串。
     * 【复杂度】O(log n)。
     */
    static String toBinary(int n) {
        if (n == 0) {
            return "0";
        }
        StringBuilder sb = new StringBuilder();
        while (n > 0) {
            sb.append(n % 2);
            n /= 2;
        }
        return sb.reverse().toString();
    }

    /**
     * 【题型】判断闰年。
     * 【思路】能被 4 整除且不能被 100 整除，或者能被 400 整除。
     * 【步骤】一个 if 组合条件即可。
     * 【易错】
     *   - 只写 n % 4 == 0 会把 1900 判成闰年。
     *   - 逻辑运算符用 && / ||，不要用位运算 & / |。
     * 【复杂度】O(1)。
     */
    static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0);
    }

    /**
     * 【题型】break 与 continue 的区别。
     * 【思路】break 结束整个循环；continue 只跳过本轮。
     * 【步骤】下面演示：遇到 3 跳过，遇到 6 终止。
     * 【易错】break 只能跳出最近一层循环；多层嵌套要用标签。
     * 【复杂度】O(n)。
     */
    static void breakContinueDemo() {
        for (int i = 1; i <= 10; i++) {
            if (i == 3) {
                continue;               // 跳过 3
            }
            if (i == 6) {
                break;                  // 到 6 整个循环结束
            }
            System.out.print(i + " ");  // 输出 1 2 4 5
        }
        System.out.println();
    }
}
