/**
 * 文件：RecursionTemplates.java
 * 模块：05 方法与递归
 * 适用题型：阶乘、斐波那契、数组求和、字符串反转、汉诺塔、递归二分查找、
 *           全排列、最大公约数、快速幂、网格路径数、爬楼梯。
 * 编译：javac -encoding UTF-8 RecursionTemplates.java
 * 运行：java RecursionTemplates
 *
 * 递归三要素（每道题都先写这三行）：
 *   1. 终止条件：什么时候直接返回，不再递归。
 *   2. 递归关系：大问题怎么变成规模更小的同类问题。
 *   3. 本层做什么：当前这一层需要处理的逻辑。
 *
 * 易错总纲：
 *   - 缺终止条件 -> StackOverflowError。
 *   - 递归后忘记恢复现场（回溯题）-> 结果被污染。
 *   - 重复子问题不记忆 -> 指数级超时。
 */
public class RecursionTemplates {

    public static void main(String[] args) {
        System.out.println("=== 1. 阶乘 ===");
        System.out.println("5! = " + factorial(5));

        System.out.println("\n=== 2. 斐波那契 ===");
        System.out.println("fib(10) = " + fib(10));
        System.out.println("fibMemo(50) = " + fibMemo(50));

        System.out.println("\n=== 3. 递归数组求和 ===");
        System.out.println(sum(new int[]{1, 2, 3, 4, 5}, 0));

        System.out.println("\n=== 4. 递归反转字符串 ===");
        System.out.println(reverse("hello"));

        System.out.println("\n=== 5. 汉诺塔（3 层） ===");
        hanoi(3, 'A', 'B', 'C');

        System.out.println("\n=== 6. 递归二分查找 ===");
        int[] sorted = {1, 3, 5, 7, 9, 11};
        System.out.println("找 7 -> 下标 " + binarySearch(sorted, 0, sorted.length - 1, 7));
        System.out.println("找 8 -> 下标 " + binarySearch(sorted, 0, sorted.length - 1, 8));

        System.out.println("\n=== 7. 全排列 ===");
        permute("ABC".toCharArray(), 0);

        System.out.println("\n=== 8. 递归最大公约数 ===");
        System.out.println("gcd(18,24) = " + gcd(18, 24));

        System.out.println("\n=== 9. 快速幂 ===");
        System.out.println("2^10 = " + power(2, 10));

        System.out.println("\n=== 10. 网格路径数 ===");
        System.out.println("3x3 网格 = " + countPaths(3, 3));

        System.out.println("\n=== 11. 爬楼梯 ===");
        System.out.println("10 级台阶 = " + climbStairs(10));
    }

    /**
     * 【题型】求 n 的阶乘。
     * 【思路】n! = n × (n-1)!，终止条件 0! = 1! = 1。
     * 【步骤】
     *   1. if (n <= 1) return 1;
     *   2. return n * factorial(n - 1);
     * 【易错】
     *   - 负数没有阶乘，要抛异常或返回 -1。
     *   - int 只能算到 12!，再大用 long 或 BigInteger。
     * 【复杂度】时间 O(n)，空间 O(n)（递归栈）。
     */
    static long factorial(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("n 不能为负数");
        }
        if (n <= 1) {
            return 1;
        }
        return n * factorial(n - 1);
    }

    /**
     * 【题型】求斐波那契第 n 项（递归版）。
     * 【思路】f(n) = f(n-1) + f(n-2)，终止条件 n <= 2 返回 1。
     * 【易错】
     *   - 朴素递归存在大量重复计算，时间复杂度 O(2^n)，n > 40 就很慢。
     *   - 考试若要求 n 较大，必须写记忆化或迭代版。
     * 【复杂度】时间 O(2^n)，空间 O(n)。
     */
    static long fib(int n) {
        if (n <= 2) {
            return 1;
        }
        return fib(n - 1) + fib(n - 2);
    }

    /**
     * 【题型】斐波那契（记忆化递归）。
     * 【思路】用一个数组保存算过的结果，下次直接取。
     * 【步骤】
     *   1. memo 全部初始化为 -1。
     *   2. 计算前先查 memo[n]，不是 -1 就直接返回。
     *   3. 算完写入 memo[n]。
     * 【易错】memo 长度要 n+1；忘记初始化 -1，0 会被误判为已计算。
     * 【复杂度】时间 O(n)，空间 O(n)。
     */
    static long fibMemo(int n) {
        long[] memo = new long[n + 1];
        java.util.Arrays.fill(memo, -1);
        return fibMemoHelper(n, memo);
    }

    static long fibMemoHelper(int n, long[] memo) {
        if (n <= 2) {
            return 1;
        }
        if (memo[n] != -1) {
            return memo[n];
        }
        memo[n] = fibMemoHelper(n - 1, memo) + fibMemoHelper(n - 2, memo);
        return memo[n];
    }

    /**
     * 【题型】递归求数组元素之和。
     * 【思路】sum(a, i) = a[i] + sum(a, i+1)，终止条件 i == length。
     * 【易错】终止条件写成 i == length-1 会漏掉最后一个元素。
     * 【复杂度】时间 O(n)，空间 O(n)。
     */
    static int sum(int[] a, int i) {
        if (i == a.length) {
            return 0;
        }
        return a[i] + sum(a, i + 1);
    }

    /**
     * 【题型】递归反转字符串。
     * 【思路】reverse(s) = reverse(s[1..]) + s[0]。
     * 【步骤】
     *   1. 长度 <= 1 直接返回。
     *   2. 返回 reverse(去掉首字符) + 首字符。
     * 【易错】每次 substring 都会新建字符串，长字符串效率低；工程上用 StringBuilder。
     * 【复杂度】时间 O(n²)（substring 复制），空间 O(n)。
     */
    static String reverse(String s) {
        if (s.length() <= 1) {
            return s;
        }
        return reverse(s.substring(1)) + s.charAt(0);
    }

    /**
     * 【题型】汉诺塔：把 n 个盘子从 from 移到 to，借助 helper。
     * 【思路】
     *   1. 先把上面 n-1 个从 from 移到 helper。
     *   2. 把最大的从 from 移到 to。
     *   3. 再把 n-1 个从 helper 移到 to。
     * 【步骤】终止条件 n == 1，直接移动并打印。
     * 【易错】
     *   - 三步的顺序不能乱，尤其是辅助柱和目标的角色互换。
     *   - 盘子数 n 稍大输出就爆炸（2^n - 1 步），考试一般 n <= 4。
     * 【复杂度】时间 O(2^n)，空间 O(n)。
     */
    static void hanoi(int n, char from, char helper, char to) {
        if (n == 1) {
            System.out.println(from + " -> " + to);
            return;
        }
        hanoi(n - 1, from, to, helper);   // 上面 n-1 个移到辅助柱
        System.out.println(from + " -> " + to); // 最大的移到目标柱
        hanoi(n - 1, helper, from, to);   // 辅助柱上的 n-1 个移到目标柱
    }

    /**
     * 【题型】递归二分查找（数组必须有序）。
     * 【思路】比较中间元素，缩小一半区间。
     * 【步骤】
     *   1. left > right 返回 -1。
     *   2. mid = left + (right - left) / 2。
     *   3. a[mid] == key 返回 mid；小于 key 搜右半；大于 key 搜左半。
     * 【易错】
     *   - mid 写成 (left + right) / 2 可能溢出（虽然 Java 里很少见）。
     *   - 递归时区间写错，造成死循环或漏查。
     * 【复杂度】时间 O(log n)，空间 O(log n)。
     */
    static int binarySearch(int[] a, int left, int right, int key) {
        if (left > right) {
            return -1;
        }
        int mid = left + (right - left) / 2;
        if (a[mid] == key) {
            return mid;
        } else if (a[mid] < key) {
            return binarySearch(a, mid + 1, right, key);
        } else {
            return binarySearch(a, left, mid - 1, key);
        }
    }

    /**
     * 【题型】全排列（回溯法）。
     * 【思路】固定第 k 位，把后面每个字符轮流换到第 k 位，再递归处理 k+1。
     * 【步骤】
     *   1. k == length 时输出一种排列。
     *   2. i 从 k 到 length-1：交换 k 与 i。
     *   3. 递归 permute(k+1)。
     *   4. 交换回来（恢复现场）。
     * 【易错】
     *   - 忘记回溯（交换回来），后面的分支会用到被污染的顺序。
     *   - 有重复字符时会产生重复排列，需要额外去重（如排序后跳过相同字符）。
     * 【复杂度】时间 O(n!)，空间 O(n)。
     */
    static void permute(char[] a, int k) {
        if (k == a.length) {
            System.out.println(new String(a));
            return;
        }
        for (int i = k; i < a.length; i++) {
            swap(a, k, i);
            permute(a, k + 1);
            swap(a, k, i);   // 恢复现场
        }
    }

    static void swap(char[] a, int i, int j) {
        char t = a[i];
        a[i] = a[j];
        a[j] = t;
    }

    /**
     * 【题型】递归求最大公约数。
     * 【思路】gcd(a,b) = gcd(b, a % b)，终止条件 b == 0。
     * 【易错】b 为 0 时返回 a；负数先取绝对值。
     * 【复杂度】时间 O(log min(a,b))，空间 O(log min(a,b))。
     */
    static int gcd(int a, int b) {
        if (b == 0) {
            return Math.abs(a);
        }
        return gcd(b, a % b);
    }

    /**
     * 【题型】快速幂：求 base^exp（exp >= 0）。
     * 【思路】分治：exp 为偶数时 a^exp = (a^(exp/2))^2；奇数时再乘一个 base。
     * 【步骤】
     *   1. exp == 0 返回 1。
     *   2. half = power(base, exp/2)。
     *   3. exp 为偶数返回 half*half；奇数返回 half*half*base。
     * 【易错】
     *   - 结果用 int 容易溢出，按题目要求改用 long。
     *   - 负指数需要返回 1 / power(base, -exp)，且 base 不能为 0。
     * 【复杂度】时间 O(log exp)，空间 O(log exp)。
     */
    static long power(long base, int exp) {
        if (exp == 0) {
            return 1;
        }
        long half = power(base, exp / 2);
        if (exp % 2 == 0) {
            return half * half;
        } else {
            return half * half * base;
        }
    }

    /**
     * 【题型】网格路径数：从 (1,1) 到 (m,n)，每次只能向右或向下。
     * 【思路】f(m,n) = f(m-1,n) + f(m,n-1)，终止条件 m==1 或 n==1 返回 1。
     * 【易错】
     *   - 终止条件写成 m==0 || n==0 也可以，但返回 1 的边界要对。
     *   - 朴素递归重复计算多，m、n 较大时应改为动态规划。
     * 【复杂度】时间 O(2^(m+n))，空间 O(m+n)。
     */
    static int countPaths(int m, int n) {
        if (m == 1 || n == 1) {
            return 1;
        }
        return countPaths(m - 1, n) + countPaths(m, n - 1);
    }

    /**
     * 【题型】爬楼梯：每次走 1 或 2 级，求走完 n 级的方法数。
     * 【思路】最后一步要么从 n-1 跨 1 级，要么从 n-2 跨 2 级，f(n)=f(n-1)+f(n-2)。
     * 【易错】
     *   - 这是斐波那契的变体，n=1 返回 1，n=2 返回 2。
     *   - n 较大时递归会超时，应改迭代。
     * 【复杂度】时间 O(2^n)，空间 O(n)。
     */
    static int climbStairs(int n) {
        if (n <= 2) {
            return n;
        }
        return climbStairs(n - 1) + climbStairs(n - 2);
    }
}
