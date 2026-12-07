/**
 * 文件：ArrayTemplates.java
 * 模块：03 数组
 * 适用题型：求最值/下标、求和平均、逆置、去重、合并、旋转、移动零、
 *           最大子数组和、二维数组转置、杨辉三角、频率统计、数组复制。
 * 编译：javac -encoding UTF-8 ArrayTemplates.java
 * 运行：java ArrayTemplates
 *
 * 通用套路：
 *   1. 先想清楚「需不需要额外空间」：能原地就原地。
 *   2. 双指针能解决大部分「删除/移动/去重/反转」问题。
 *   3. 所有下标都检查 0 ~ length-1 的边界。
 */
public class ArrayTemplates {

    public static void main(String[] args) {
        int[] a = {3, 1, 9, 7, 5};

        System.out.println("=== 1. 最值与下标 ===");
        System.out.println("最大值下标 = " + maxIndex(a) + "，值 = " + a[maxIndex(a)]);

        System.out.println("\n=== 2. 求和与平均 ===");
        System.out.println("sum = " + sum(a) + "，avg = " + average(a));

        System.out.println("\n=== 3. 判断是否有序 ===");
        System.out.println("升序？" + isSorted(new int[]{1, 2, 2, 5}));
        System.out.println("升序？" + isSorted(new int[]{1, 3, 2}));

        System.out.println("\n=== 4. 原地逆置 ===");
        int[] b = {1, 2, 3, 4, 5};
        reverse(b);
        System.out.println(java.util.Arrays.toString(b));

        System.out.println("\n=== 5. 第二大的数 ===");
        System.out.println("secondMax = " + secondMax(new int[]{3, 9, 9, 1}));

        System.out.println("\n=== 6. 有序数组去重 ===");
        System.out.println(java.util.Arrays.toString(
                removeDuplicatesSorted(new int[]{1, 1, 2, 2, 3, 4, 4})));

        System.out.println("\n=== 7. 无序数组去重（保留首次出现顺序） ===");
        System.out.println(java.util.Arrays.toString(
                removeDuplicatesUnsorted(new int[]{3, 1, 3, 2, 1, 4})));

        System.out.println("\n=== 8. 合并两个有序数组 ===");
        System.out.println(java.util.Arrays.toString(
                mergeSorted(new int[]{1, 3, 5}, new int[]{2, 4, 6})));

        System.out.println("\n=== 9. 左旋 k 位 ===");
        int[] c = {1, 2, 3, 4, 5};
        rotateLeft(c, 2);
        System.out.println(java.util.Arrays.toString(c));

        System.out.println("\n=== 10. 移动零 ===");
        int[] d = {0, 1, 0, 3, 12};
        moveZeroes(d);
        System.out.println(java.util.Arrays.toString(d));

        System.out.println("\n=== 11. 最大子数组和 ===");
        System.out.println(maxSubArray(new int[]{-2, 1, -3, 4, -1, 2, 1, -5, 4}));

        System.out.println("\n=== 12. 矩阵转置 ===");
        int[][] m = {{1, 2, 3}, {4, 5, 6}};
        printMatrix(transpose(m));

        System.out.println("\n=== 13. 杨辉三角 ===");
        printMatrix(yangHui(5));

        System.out.println("\n=== 14. 频率统计 ===");
        System.out.println(java.util.Arrays.toString(
                frequency(new int[]{1, 2, 2, 3, 3, 3})));

        System.out.println("\n=== 15. 数组复制四种方式 ===");
        copyWaysDemo();
    }

    /**
     * 【题型】求数组最大值及其下标。
     * 【思路】假设第一个元素最大，从第二个开始逐个比较，遇到更大就更新值和下标。
     * 【步骤】
     *   1. max = a[0]，index = 0。
     *   2. i 从 1 遍历到 length-1。
     *   3. 若 a[i] > max，更新 max 和 index。
     * 【易错】
     *   - max 不能初始化为 0：数组全是负数时会返回错误的 0。
     *   - 要求最小下标还是任意一个，比较条件用 > 还是 >= 要看清题意。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static int maxIndex(int[] a) {
        if (a == null || a.length == 0) {
            throw new IllegalArgumentException("数组不能为空");
        }
        int maxIndex = 0;
        for (int i = 1; i < a.length; i++) {
            if (a[i] > a[maxIndex]) {
                maxIndex = i;
            }
        }
        return maxIndex;
    }

    static int sum(int[] a) {
        int sum = 0;
        for (int x : a) {
            sum += x;
        }
        return sum;
    }

    /**
     * 【题型】求平均值。
     * 【思路】先求和，再除以长度；注意整数除法会丢小数。
     * 【易错】写成 sum / a.length 得到的是整数；要强转 (double) 或乘 1.0。
     * 【复杂度】O(n)。
     */
    static double average(int[] a) {
        if (a.length == 0) {
            return 0;
        }
        return (double) sum(a) / a.length;
    }

    /**
     * 【题型】判断数组是否按升序排列（允许相等）。
     * 【思路】相邻比较，只要出现 a[i] > a[i+1] 就返回 false。
     * 【易错】
     *   - 循环到 length-2 即可，写成 length-1 会访问 a[length] 越界。
     *   - 「非递减」允许相等，所以用 > 而不是 >=。
     * 【复杂度】O(n)。
     */
    static boolean isSorted(int[] a) {
        for (int i = 0; i < a.length - 1; i++) {
            if (a[i] > a[i + 1]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 【题型】原地逆置数组。
     * 【思路】双指针：i 从头、j 从尾，交换后向中间靠拢。
     * 【步骤】
     *   1. i = 0，j = length - 1。
     *   2. while (i < j) { swap; i++; j--; }
     * 【易错】
     *   - 循环条件写成 i <= j 也能跑，但中间元素会自己和自己换，多一次无用操作。
     *   - 只遍历一半，不要写成 i < length，否则会换回去。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static void reverse(int[] a) {
        int i = 0, j = a.length - 1;
        while (i < j) {
            int t = a[i];
            a[i] = a[j];
            a[j] = t;
            i++;
            j--;
        }
    }

    /**
     * 【题型】求第二大（不要求下标，允许重复值）。
     * 【思路】维护 max 和 second，一次遍历。
     * 【步骤】
     *   1. 初始化 max = Integer.MIN_VALUE，second = Integer.MIN_VALUE。
     *   2. 若 x > max：second = max; max = x。
     *   3. 否则若 x > second 且 x != max：second = x。
     * 【易错】
     *   - 初始化为 0，全负数会错。
     *   - 不判断 x != max，会把重复的最大值当成第二大。
     *   - 不存在第二大的情况（全部相等）要返回一个约定的值或抛异常。
     * 【复杂度】O(n)。
     */
    static int secondMax(int[] a) {
        int max = Integer.MIN_VALUE;
        int second = Integer.MIN_VALUE;
        for (int x : a) {
            if (x > max) {
                second = max;
                max = x;
            } else if (x > second && x != max) {
                second = x;
            }
        }
        if (second == Integer.MIN_VALUE) {
            throw new IllegalArgumentException("不存在第二大的数");
        }
        return second;
    }

    /**
     * 【题型】有序数组原地去重，返回去重后的长度或新数组。
     * 【思路】快慢指针：slow 指向已去重部分的最后一个位置，fast 向后扫描。
     * 【步骤】
     *   1. 空数组直接返回。
     *   2. slow = 0。
     *   3. fast 从 1 开始：若 a[fast] != a[slow]，slow++ 后把 a[fast] 写到 a[slow]。
     *   4. 返回 slow + 1（长度）。
     * 【易错】
     *   - 前提是数组已排序；无序数组不能这么做。
     *   - 返回的是长度，不是最后一个下标。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static int[] removeDuplicatesSorted(int[] a) {
        if (a.length == 0) {
            return new int[0];
        }
        int slow = 0;
        for (int fast = 1; fast < a.length; fast++) {
            if (a[fast] != a[slow]) {
                slow++;
                a[slow] = a[fast];
            }
        }
        return java.util.Arrays.copyOf(a, slow + 1);
    }

    /**
     * 【题型】无序数组去重，保留首次出现的顺序。
     * 【思路】LinkedHashSet 去重且保留插入顺序，再转回数组。
     * 【步骤】
     *   1. 新建 LinkedHashSet<Integer>。
     *   2. 遍历数组，add 进 set。
     *   3. 按 set 的顺序写回 int[]。
     * 【易错】
     *   - 用 HashSet 会丢失顺序。
     *   - 不能直接 set.toArray() 得到 int[]，只能得到 Integer[]，需要拆箱。
     * 【复杂度】时间 O(n)，空间 O(n)。
     */
    static int[] removeDuplicatesUnsorted(int[] a) {
        java.util.LinkedHashSet<Integer> set = new java.util.LinkedHashSet<>();
        for (int x : a) {
            set.add(x);
        }
        int[] result = new int[set.size()];
        int i = 0;
        for (int x : set) {
            result[i++] = x;
        }
        return result;
    }

    /**
     * 【题型】合并两个已排序数组，结果仍有序。
     * 【思路】归并的双指针：谁小先放谁，剩下的一段直接接上。
     * 【步骤】
     *   1. 新建结果数组，长度是两数组长度之和。
     *   2. i、j 分别指向两个数组，k 指向结果。
     *   3. 比较 a[i] 与 b[j]，小的放入结果并后移。
     *   4. 其中一个走完后，把另一个剩余部分复制过去。
     * 【易错】
     *   - 忘记处理剩余部分，结果会少元素。
     *   - 边界：一个数组为空时直接返回另一个的副本。
     * 【复杂度】时间 O(m+n)，空间 O(m+n)。
     */
    static int[] mergeSorted(int[] a, int[] b) {
        int[] result = new int[a.length + b.length];
        int i = 0, j = 0, k = 0;
        while (i < a.length && j < b.length) {
            if (a[i] <= b[j]) {
                result[k++] = a[i++];
            } else {
                result[k++] = b[j++];
            }
        }
        while (i < a.length) {
            result[k++] = a[i++];
        }
        while (j < b.length) {
            result[k++] = b[j++];
        }
        return result;
    }

    /**
     * 【题型】数组左旋 k 位（1,2,3,4,5 左旋 2 位 -> 3,4,5,1,2）。
     * 【思路】三次反转：整体反转 → 反转前 n-k 个 → 反转后 k 个。
     * 【步骤】
     *   1. k 先对 n 取模，处理 k > n 和 k = 0。
     *   2. reverse(a, 0, n-1)。
     *   3. reverse(a, 0, n-k-1)。
     *   4. reverse(a, n-k, n-1)。
     * 【易错】
     *   - 忘记 k %= n，k 大于长度时下标越界。
     *   - 三次反转的区间写错，画个 5 个元素的例子验算。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static void rotateLeft(int[] a, int k) {
        int n = a.length;
        if (n == 0) {
            return;
        }
        k %= n;
        if (k == 0) {
            return;
        }
        reverseRange(a, 0, n - 1);
        reverseRange(a, 0, n - k - 1);
        reverseRange(a, n - k, n - 1);
    }

    static void reverseRange(int[] a, int left, int right) {
        while (left < right) {
            int t = a[left];
            a[left] = a[right];
            a[right] = t;
            left++;
            right--;
        }
    }

    /**
     * 【题型】移动零：把所有 0 移到末尾，非零元素保持相对顺序。
     * 【思路】快慢指针：slow 指向下一个非零该放的位置，fast 扫描。
     * 【步骤】
     *   1. slow = 0。
     *   2. fast 从 0 遍历：若 a[fast] != 0，写到 a[slow]，slow++。
     *   3. 从 slow 到末尾全部填 0。
     * 【易错】
     *   - 交换写法也可以，但要保证非零顺序不变。
     *   - 最后忘记补零，数组尾部会残留旧值。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static void moveZeroes(int[] a) {
        int slow = 0;
        for (int fast = 0; fast < a.length; fast++) {
            if (a[fast] != 0) {
                a[slow++] = a[fast];
            }
        }
        while (slow < a.length) {
            a[slow++] = 0;
        }
    }

    /**
     * 【题型】最大子数组和（连续子数组）。
     * 【思路】Kadane 算法：以当前元素结尾的最大和，要么接上前面，要么从自己重新开始。
     * 【步骤】
     *   1. current = a[0]，max = a[0]。
     *   2. 从 i=1 遍历：current = max(a[i], current + a[i])。
     *   3. max = max(max, current)。
     * 【易错】
     *   - 两个变量都初始化为 0，全负数数组会返回 0。
     *   - 题目要求「连续」还是「不连续」要看清。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static int maxSubArray(int[] a) {
        int current = a[0];
        int max = a[0];
        for (int i = 1; i < a.length; i++) {
            current = Math.max(a[i], current + a[i]);
            max = Math.max(max, current);
        }
        return max;
    }

    /**
     * 【题型】矩阵转置（m 行 n 列 -> n 行 m 列）。
     * 【思路】新建 n×m 数组，把 a[i][j] 放到 result[j][i]。
     * 【步骤】
     *   1. 读取行数 m、列数 n。
     *   2. new int[n][m]。
     *   3. 双层循环赋值。
     * 【易错】
     *   - 新数组维度写反，变成 [m][n]。
     *   - 原地转置只适用于方阵；非方阵必须新建。
     * 【复杂度】时间 O(m×n)，空间 O(m×n)。
     */
    static int[][] transpose(int[][] a) {
        int m = a.length;
        int n = a[0].length;
        int[][] result = new int[n][m];
        for (int i = 0; i < m; i++) {
            for (int j = 0; j < n; j++) {
                result[j][i] = a[i][j];
            }
        }
        return result;
    }

    /**
     * 【题型】生成杨辉三角前 n 行。
     * 【思路】每行首尾是 1，中间元素等于上一行左上方 + 正上方。
     * 【步骤】
     *   1. new int[n][]，第 i 行长度 i+1。
     *   2. 每行 t[i][0] = t[i][i] = 1。
     *   3. j 从 1 到 i-1：t[i][j] = t[i-1][j-1] + t[i-1][j]。
     * 【易错】
     *   - 二维数组只开外层时，每行必须单独 new。
     *   - 内层循环边界写成 j < i，会把最后一个 1 覆盖掉。
     * 【复杂度】时间 O(n²)，空间 O(n²)。
     */
    static int[][] yangHui(int n) {
        int[][] t = new int[n][];
        for (int i = 0; i < n; i++) {
            t[i] = new int[i + 1];
            t[i][0] = 1;
            t[i][i] = 1;
            for (int j = 1; j < i; j++) {
                t[i][j] = t[i - 1][j - 1] + t[i - 1][j];
            }
        }
        return t;
    }

    /**
     * 【题型】统计每个数字出现的次数（数字范围 0~max）。
     * 【思路】用数组下标当数字，值当计数器，这是最简单的「哈希」。
     * 【步骤】
     *   1. 先找最大值确定计数数组长度。
     *   2. 遍历原数组，count[a[i]]++。
     * 【易错】
     *   - 数字有负数时不能直接当下标，需要偏移或改用 HashMap。
     *   - 最大值很大时会浪费空间。
     * 【复杂度】时间 O(n+max)，空间 O(max)。
     */
    static int[] frequency(int[] a) {
        int max = 0;
        for (int x : a) {
            max = Math.max(max, x);
        }
        int[] count = new int[max + 1];
        for (int x : a) {
            count[x]++;
        }
        return count;
    }

    /**
     * 【题型】数组复制的四种方式及深浅拷贝判断。
     * 【思路】
     *   1. for 循环：逐个赋值，最灵活。
     *   2. System.arraycopy：native，最快，可指定区间。
     *   3. Arrays.copyOf：返回新数组，可扩容。
     *   4. clone：返回新数组，浅拷贝。
     * 【易错】
     *   - Arrays.copyOf 必须接收返回值，原数组不变。
     *   - 对象数组的复制是浅拷贝，元素引用仍指向同一批对象。
     * 【复杂度】O(n)。
     */
    static void copyWaysDemo() {
        int[] src = {1, 2, 3, 4, 5};

        int[] byLoop = new int[src.length];
        for (int i = 0; i < src.length; i++) {
            byLoop[i] = src[i];
        }

        int[] byArraycopy = new int[src.length];
        System.arraycopy(src, 0, byArraycopy, 0, src.length);

        int[] byCopyOf = java.util.Arrays.copyOf(src, 7); // 扩容，后两位补 0

        int[] byClone = src.clone();

        System.out.println("for        : " + java.util.Arrays.toString(byLoop));
        System.out.println("arraycopy  : " + java.util.Arrays.toString(byArraycopy));
        System.out.println("copyOf     : " + java.util.Arrays.toString(byCopyOf));
        System.out.println("clone      : " + java.util.Arrays.toString(byClone));
    }

    static void printMatrix(int[][] m) {
        for (int[] row : m) {
            System.out.println(java.util.Arrays.toString(row));
        }
    }
}
