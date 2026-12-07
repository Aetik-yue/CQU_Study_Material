/**
 * 文件：SortSearchTemplates.java
 * 模块：06 排序与查找
 * 适用题型：手写冒泡/选择/插入/快速/归并/计数排序，顺序查找、二分查找、
 *           查找第一个/最后一个等于 key 的位置、对象数组排序。
 * 编译：javac -encoding UTF-8 SortSearchTemplates.java
 * 运行：java SortSearchTemplates
 *
 * 选型速记：
 *   - 数据量小、要求稳定、允许 O(n²)：冒泡 / 插入。
 *   - 数据量小、交换次数少：选择。
 *   - 一般场景、平均最快：快速排序（不稳定）。
 *   - 要求稳定、O(n log n)：归并排序。
 *   - 整数范围小：计数排序 O(n+k)。
 *   - 有序数组查找：二分 O(log n)；无序：顺序 O(n)。
 */
public class SortSearchTemplates {

    public static void main(String[] args) {
        int[] a = {5, 2, 9, 1, 5, 6};

        System.out.println("原数组: " + java.util.Arrays.toString(a));

        int[] bubble = a.clone();
        bubbleSort(bubble);
        System.out.println("冒泡: " + java.util.Arrays.toString(bubble));

        int[] selection = a.clone();
        selectionSort(selection);
        System.out.println("选择: " + java.util.Arrays.toString(selection));

        int[] insertion = a.clone();
        insertionSort(insertion);
        System.out.println("插入: " + java.util.Arrays.toString(insertion));

        int[] quick = a.clone();
        quickSort(quick, 0, quick.length - 1);
        System.out.println("快速: " + java.util.Arrays.toString(quick));

        int[] merge = a.clone();
        mergeSort(merge, 0, merge.length - 1);
        System.out.println("归并: " + java.util.Arrays.toString(merge));

        int[] counting = {4, 2, 2, 8, 3, 3, 1};
        countingSort(counting);
        System.out.println("计数: " + java.util.Arrays.toString(counting));

        int[] sorted = {1, 3, 3, 3, 5, 7, 9};
        System.out.println("\n顺序查找 5 -> " + sequentialSearch(sorted, 5));
        System.out.println("二分查找 7 -> " + binarySearch(sorted, 7));
        System.out.println("二分查找 4 -> " + binarySearch(sorted, 4));
        System.out.println("lowerBound(3) -> " + lowerBound(sorted, 3));
        System.out.println("upperBound(3) -> " + upperBound(sorted, 3));
        System.out.println("第一个 3 -> " + firstIndexOf(sorted, 3));
        System.out.println("最后一个 3 -> " + lastIndexOf(sorted, 3));

        System.out.println("\n=== 对象数组排序 ===");
        Student[] students = {
                new Student("张三", 90),
                new Student("李四", 95),
                new Student("王五", 90)
        };
        java.util.Arrays.sort(students, (x, y) -> {
            if (x.score != y.score) {
                return y.score - x.score;        // 分数降序
            }
            return x.name.compareTo(y.name);     // 同分按姓名升序
        });
        System.out.println(java.util.Arrays.toString(students));
    }

    /**
     * 【题型】手写冒泡排序。
     * 【思路】相邻两两比较，大的往后冒；每轮结束，末尾就多一个有序元素。
     * 【步骤】
     *   1. 外层 i 控制轮数，共 n-1 轮。
     *   2. 内层 j 从 0 到 n-1-i，比较 a[j] 与 a[j+1]。
     *   3. 如果 a[j] > a[j+1] 就交换。
     *   4. 用 flag 标记本轮是否交换，没交换说明已有序，可提前结束。
     * 【易错】
     *   - 内层边界写成 n-1，会访问 a[n]，越界。
     *   - 忘记 flag 优化不影响正确性，但最好写上。
     * 【复杂度】时间 O(n²)，最好 O(n)（已有序）；空间 O(1)；稳定。
     */
    static void bubbleSort(int[] a) {
        int n = a.length;
        for (int i = 0; i < n - 1; i++) {
            boolean swapped = false;
            for (int j = 0; j < n - 1 - i; j++) {
                if (a[j] > a[j + 1]) {
                    swap(a, j, j + 1);
                    swapped = true;
                }
            }
            if (!swapped) {
                break;
            }
        }
    }

    /**
     * 【题型】手写选择排序。
     * 【思路】每轮从未排序区间选出最小值，放到未排序区间的第一个位置。
     * 【步骤】
     *   1. i 从 0 到 n-2。
     *   2. 假设 i 是最小值下标 min。
     *   3. j 从 i+1 到 n-1，若 a[j] < a[min]，更新 min。
     *   4. 若 min != i，交换。
     * 【易错】
     *   - 每轮只交换一次，不要在内层循环里交换。
     *   - 内层从 i+1 开始，不是 0。
     * 【复杂度】时间 O(n²)，空间 O(1)；不稳定。
     */
    static void selectionSort(int[] a) {
        int n = a.length;
        for (int i = 0; i < n - 1; i++) {
            int min = i;
            for (int j = i + 1; j < n; j++) {
                if (a[j] < a[min]) {
                    min = j;
                }
            }
            if (min != i) {
                swap(a, i, min);
            }
        }
    }

    /**
     * 【题型】手写插入排序。
     * 【思路】把 a[i] 插入到前面已经有序的区间中，像整理扑克牌。
     * 【步骤】
     *   1. i 从 1 到 n-1，current = a[i]。
     *   2. j 从 i-1 往前，只要 a[j] > current 就后移。
     *   3. 把 current 放到 j+1。
     * 【易错】
     *   - 内层用 while，j 可能减到 -1，最后要放 j+1。
     *   - 数据基本有序时插入排序很快，适合小数组。
     * 【复杂度】时间 O(n²)，最好 O(n)；空间 O(1)；稳定。
     */
    static void insertionSort(int[] a) {
        for (int i = 1; i < a.length; i++) {
            int current = a[i];
            int j = i - 1;
            while (j >= 0 && a[j] > current) {
                a[j + 1] = a[j];
                j--;
            }
            a[j + 1] = current;
        }
    }

    /**
     * 【题型】手写快速排序。
     * 【思路】选一个基准（这里取最右元素），把小于基准的放左边、大于的放右边，
     *         再对左右两段递归。
     * 【步骤】
     *   1. low >= high 时返回（区间只剩 0 或 1 个元素）。
     *   2. partition 返回基准最终位置 p。
     *   3. 递归 [low, p-1] 和 [p+1, high]。
     * 【易错】
     *   - partition 里 i 从 low 开始，j 从 low 到 high-1。
     *   - 最后交换 a[i] 与 a[high]，返回 i。
     *   - 已有序数组退化为 O(n²)，可随机选基准优化。
     * 【复杂度】平均 O(n log n)，最坏 O(n²)；空间 O(log n)；不稳定。
     */
    static void quickSort(int[] a, int low, int high) {
        if (low >= high) {
            return;
        }
        int p = partition(a, low, high);
        quickSort(a, low, p - 1);
        quickSort(a, p + 1, high);
    }

    static int partition(int[] a, int low, int high) {
        int pivot = a[high];
        int i = low;
        for (int j = low; j < high; j++) {
            if (a[j] < pivot) {
                swap(a, i, j);
                i++;
            }
        }
        swap(a, i, high);
        return i;
    }

    /**
     * 【题型】手写归并排序。
     * 【思路】分治：把数组分成两半，分别排好，再合并两个有序段。
     * 【步骤】
     *   1. left >= right 返回。
     *   2. mid = left + (right-left)/2。
     *   3. 递归排左半、右半。
     *   4. merge 合并。
     * 【易错】
     *   - merge 需要临时数组，长度是 right-left+1。
     *   - 合并时先比小，再把剩余部分接上。
     * 【复杂度】时间 O(n log n)，空间 O(n)；稳定。
     */
    static void mergeSort(int[] a, int left, int right) {
        if (left >= right) {
            return;
        }
        int mid = left + (right - left) / 2;
        mergeSort(a, left, mid);
        mergeSort(a, mid + 1, right);
        merge(a, left, mid, right);
    }

    static void merge(int[] a, int left, int mid, int right) {
        int[] temp = new int[right - left + 1];
        int i = left, j = mid + 1, k = 0;
        while (i <= mid && j <= right) {
            if (a[i] <= a[j]) {
                temp[k++] = a[i++];
            } else {
                temp[k++] = a[j++];
            }
        }
        while (i <= mid) {
            temp[k++] = a[i++];
        }
        while (j <= right) {
            temp[k++] = a[j++];
        }
        for (int t = 0; t < temp.length; t++) {
            a[left + t] = temp[t];
        }
    }

    /**
     * 【题型】计数排序（非负整数，范围不大）。
     * 【思路】统计每个值出现次数，再按值从小到大写回原数组。
     * 【步骤】
     *   1. 找最大值 max。
     *   2. count[值]++。
     *   3. 遍历 count，把值写回 a。
     * 【易错】
     *   - 只能处理非负整数；有负数要加偏移量。
     *   - max 很大时会浪费大量空间。
     * 【复杂度】时间 O(n+max)，空间 O(max)；稳定（按计数写回）。
     */
    static void countingSort(int[] a) {
        if (a.length == 0) {
            return;
        }
        int max = a[0];
        for (int x : a) {
            max = Math.max(max, x);
        }
        int[] count = new int[max + 1];
        for (int x : a) {
            count[x]++;
        }
        int idx = 0;
        for (int value = 0; value <= max; value++) {
            for (int k = 0; k < count[value]; k++) {
                a[idx++] = value;
            }
        }
    }

    /**
     * 【题型】顺序查找。
     * 【思路】从头到尾逐个比较，找到返回下标，找不到返回 -1。
     * 【易错】返回 -1 而不是 0；0 是合法下标。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static int sequentialSearch(int[] a, int key) {
        for (int i = 0; i < a.length; i++) {
            if (a[i] == key) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 【题型】二分查找（迭代版，数组必须升序）。
     * 【思路】每次取中间元素比较，排除一半区间。
     * 【步骤】
     *   1. left = 0，right = n-1。
     *   2. while (left <= right)。
     *   3. mid = left + (right-left)/2。
     *   4. 相等返回 mid；小于 key 去右半；大于 key 去左半。
     * 【易错】
     *   - 循环条件写成 left < right 会漏掉最后一个元素。
     *   - 数组必须先排序，否则结果不可靠。
     * 【复杂度】时间 O(log n)，空间 O(1)。
     */
    static int binarySearch(int[] a, int key) {
        int left = 0;
        int right = a.length - 1;
        while (left <= right) {
            int mid = left + (right - left) / 2;
            if (a[mid] == key) {
                return mid;
            } else if (a[mid] < key) {
                left = mid + 1;
            } else {
                right = mid - 1;
            }
        }
        return -1;
    }

    /**
     * 【题型】查找第一个 >= key 的位置（lowerBound）。
     * 【思路】二分收缩：a[mid] < key 说明答案在右边，否则答案可能就是 mid。
     * 【易错】返回值的范围是 0 ~ n，可能等于 n（表示所有元素都小于 key）。
     * 【复杂度】O(log n)。
     */
    static int lowerBound(int[] a, int key) {
        int left = 0;
        int right = a.length;
        while (left < right) {
            int mid = (left + right) >>> 1;
            if (a[mid] < key) {
                left = mid + 1;
            } else {
                right = mid;
            }
        }
        return left;
    }

    /**
     * 【题型】查找第一个 > key 的位置（upperBound）。
     * 【思路】与 lowerBound 只差一个等号：a[mid] <= key 时去右边。
     * 【易错】不要把 <= 写成 <，否则会停在第一个等于 key 的位置。
     * 【复杂度】O(log n)。
     */
    static int upperBound(int[] a, int key) {
        int left = 0;
        int right = a.length;
        while (left < right) {
            int mid = (left + right) >>> 1;
            if (a[mid] <= key) {
                left = mid + 1;
            } else {
                right = mid;
            }
        }
        return left;
    }

    /** 【题型】有序数组中 key 第一次出现的下标；不存在返回 -1。 */
    static int firstIndexOf(int[] a, int key) {
        int idx = lowerBound(a, key);
        return (idx < a.length && a[idx] == key) ? idx : -1;
    }

    /** 【题型】有序数组中 key 最后一次出现的下标；不存在返回 -1。 */
    static int lastIndexOf(int[] a, int key) {
        int idx = upperBound(a, key) - 1;
        return (idx >= 0 && a[idx] == key) ? idx : -1;
    }

    static void swap(int[] a, int i, int j) {
        int t = a[i];
        a[i] = a[j];
        a[j] = t;
    }

    /**
     * 对象数组排序用的元素类。
     * 考试时若要求「按分数降序、同分按姓名升序」，直接套这个 Comparator。
     */
    static class Student {
        String name;
        int score;

        Student(String name, int score) {
            this.name = name;
            this.score = score;
        }

        @Override
        public String toString() {
            return name + ":" + score;
        }
    }
}
