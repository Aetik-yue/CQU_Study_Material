/**
 * 文件：DataStructureTemplates.java
 * 模块：07 数据结构基本操作
 * 适用题型：手写动态数组、栈、循环队列、单链表（增删改查/反转/找中点）、
 *           二叉树（BST 插入/三种遍历/高度/叶子数）、HashMap 词频、堆求 Top-K。
 * 编译：javac -encoding UTF-8 DataStructureTemplates.java
 * 运行：java DataStructureTemplates
 *
 * 考试策略：
 *   1. 先定义结点/数组 + size 这些「状态」。
 *   2. 再写构造、扩容、边界检查。
 *   3. 最后写主操作，每步都在注释里标出「边界情况」。
 */
public class DataStructureTemplates {

    public static void main(String[] args) {
        System.out.println("=== 1. 动态数组 ===");
        MyArrayList list = new MyArrayList();
        for (int i = 1; i <= 5; i++) {
            list.add(i * 10);
        }
        System.out.println("初始: " + list);
        list.remove(2);
        System.out.println("删除下标 2: " + list + "，size=" + list.size());

        System.out.println("\n=== 2. 栈 ===");
        MyStack stack = new MyStack();
        stack.push(1);
        stack.push(2);
        stack.push(3);
        System.out.println("peek=" + stack.peek() + "，pop=" + stack.pop() + "，剩余=" + stack);

        System.out.println("\n=== 3. 循环队列 ===");
        MyQueue queue = new MyQueue();
        queue.offer(1);
        queue.offer(2);
        queue.offer(3);
        System.out.println("poll=" + queue.poll() + "，peek=" + queue.peek());

        System.out.println("\n=== 4. 单链表 ===");
        ListNode head = buildList(1, 2, 3, 4, 5);
        System.out.print("原链表: ");
        printList(head);
        head = reverseList(head);
        System.out.print("反转后: ");
        printList(head);
        System.out.println("中间结点: " + findMiddle(head).val);
        head = deleteValue(head, 3);
        System.out.print("删除 3: ");
        printList(head);

        System.out.println("\n=== 5. 二叉搜索树 ===");
        TreeNode root = null;
        int[] values = {5, 3, 8, 1, 4, 7, 9};
        for (int v : values) {
            root = insertBST(root, v);
        }
        System.out.print("中序: ");
        inorder(root);
        System.out.println();
        System.out.print("前序: ");
        preorder(root);
        System.out.println();
        System.out.print("后序: ");
        postorder(root);
        System.out.println();
        System.out.println("高度: " + height(root) + "，叶子数: " + countLeaves(root));

        System.out.println("\n=== 6. HashMap 词频 ===");
        countWords("java spring java jdbc spring java");

        System.out.println("\n=== 7. 堆求 Top-K ===");
        int[] nums = {3, 1, 5, 12, 2, 11, 8};
        System.out.println("最大的 3 个: " + topK(nums, 3));
    }

    // ==================================================================
    // 1. 动态数组
    // ==================================================================

    /**
     * 【题型】手写一个能自动扩容的 int 动态数组。
     * 【思路】内部维护 int[] data 和 size；容量不够时翻倍复制。
     * 【关键步骤】
     *   1. add：先判断容量，不够就 grow，再放到 size 位置，size++。
     *   2. get/set：先做下标检查。
     *   3. remove：把后面的元素前移一位，size--。
     * 【易错】
     *   - size 是「元素个数」，不是数组容量，也不是最后一个下标。
     *   - remove 后最后一个位置虽还在数组里，但已不属于有效区间。
     * 【复杂度】add 均摊 O(1)，get/set O(1)，remove O(n)。
     */
    static class MyArrayList {
        private int[] data = new int[4];
        private int size = 0;

        void add(int value) {
            if (size == data.length) {
                grow();
            }
            data[size++] = value;
        }

        int get(int index) {
            checkIndex(index);
            return data[index];
        }

        void set(int index, int value) {
            checkIndex(index);
            data[index] = value;
        }

        int remove(int index) {
            checkIndex(index);
            int old = data[index];
            for (int i = index; i < size - 1; i++) {
                data[i] = data[i + 1];
            }
            size--;
            return old;
        }

        int size() {
            return size;
        }

        private void grow() {
            data = java.util.Arrays.copyOf(data, data.length * 2);
        }

        private void checkIndex(int index) {
            if (index < 0 || index >= size) {
                throw new IndexOutOfBoundsException("下标越界: " + index);
            }
        }

        @Override
        public String toString() {
            return java.util.Arrays.toString(java.util.Arrays.copyOf(data, size));
        }
    }

    // ==================================================================
    // 2. 栈（后进先出）
    // ==================================================================

    /**
     * 【题型】用数组实现栈：push / pop / peek / isEmpty。
     * 【思路】top 指向栈顶元素，初始 -1；入栈先 ++top，出栈返回后 --top。
     * 【易错】
     *   - top 初始化为 0 会让第一个元素位置错乱。
     *   - 出栈前必须判空，否则下标 -1。
     * 【复杂度】push/pop/peek 均摊 O(1)。
     */
    static class MyStack {
        private int[] data = new int[8];
        private int top = -1;

        void push(int value) {
            if (top == data.length - 1) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            data[++top] = value;
        }

        int pop() {
            if (isEmpty()) {
                throw new IllegalStateException("栈为空");
            }
            return data[top--];
        }

        int peek() {
            if (isEmpty()) {
                throw new IllegalStateException("栈为空");
            }
            return data[top];
        }

        boolean isEmpty() {
            return top == -1;
        }

        int size() {
            return top + 1;
        }

        @Override
        public String toString() {
            return java.util.Arrays.toString(java.util.Arrays.copyOf(data, top + 1));
        }
    }

    // ==================================================================
    // 3. 循环队列（先进先出）
    // ==================================================================

    /**
     * 【题型】用数组实现循环队列：offer / poll / peek。
     * 【思路】head 指向队首，tail 指向下一个入队位置，size 记录元素个数。
     * 【关键步骤】
     *   1. 入队：data[tail] = v；tail = (tail+1) % capacity；size++。
     *   2. 出队：取 data[head]；head = (head+1) % capacity；size--。
     *   3. 扩容：把元素按 head 开始的顺序复制到新数组，head=0，tail=size。
     * 【易错】
     *   - 判空用 size == 0，不要用 head == tail（满和空都会相等）。
     *   - 扩容后必须重置 head 和 tail。
     * 【复杂度】均摊 O(1)。
     */
    static class MyQueue {
        private int[] data = new int[8];
        private int head = 0;
        private int tail = 0;
        private int size = 0;

        void offer(int value) {
            if (size == data.length) {
                grow();
            }
            data[tail] = value;
            tail = (tail + 1) % data.length;
            size++;
        }

        int poll() {
            if (size == 0) {
                throw new IllegalStateException("队列为空");
            }
            int value = data[head];
            head = (head + 1) % data.length;
            size--;
            return value;
        }

        int peek() {
            if (size == 0) {
                throw new IllegalStateException("队列为空");
            }
            return data[head];
        }

        boolean isEmpty() {
            return size == 0;
        }

        private void grow() {
            int[] bigger = new int[data.length * 2];
            for (int i = 0; i < size; i++) {
                bigger[i] = data[(head + i) % data.length];
            }
            data = bigger;
            head = 0;
            tail = size;
        }
    }

    // ==================================================================
    // 4. 单链表
    // ==================================================================

    /**
     * 单链表结点。
     * 【模板】考试时先写这个，再写操作。
     */
    static class ListNode {
        int val;
        ListNode next;

        ListNode(int val) {
            this.val = val;
        }
    }

    /**
     * 【题型】根据数组快速构建链表（尾插法）。
     * 【思路】用 dummy 哑结点统一处理「空链表」和「非空链表」。
     * 【易错】不建 dummy 的话，插入第一个结点要单独判断 head == null。
     * 【复杂度】O(n)。
     */
    static ListNode buildList(int... values) {
        ListNode dummy = new ListNode(0);
        ListNode tail = dummy;
        for (int v : values) {
            tail.next = new ListNode(v);
            tail = tail.next;
        }
        return dummy.next;
    }

    /** 【题型】遍历打印链表。 */
    static void printList(ListNode head) {
        ListNode cur = head;
        while (cur != null) {
            System.out.print(cur.val);
            if (cur.next != null) {
                System.out.print(" -> ");
            }
            cur = cur.next;
        }
        System.out.println();
    }

    /**
     * 【题型】反转单链表（迭代法）。
     * 【思路】用 prev、cur、next 三个指针，逐个把 next 指回 prev。
     * 【步骤】
     *   1. prev = null，cur = head。
     *   2. while (cur != null)：先保存 next，再 cur.next = prev，然后 prev = cur，cur = next。
     *   3. 返回 prev（新的头结点）。
     * 【易错】
     *   - 不先保存 next，反转后找不到后面的结点。
     *   - 返回的是 prev，不是 cur（cur 已经是 null）。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static ListNode reverseList(ListNode head) {
        ListNode prev = null;
        ListNode cur = head;
        while (cur != null) {
            ListNode next = cur.next;
            cur.next = prev;
            prev = cur;
            cur = next;
        }
        return prev;
    }

    /**
     * 【题型】找链表中间结点（若有偶数个，返回第二个中间结点）。
     * 【思路】快慢指针：slow 走一步，fast 走两步。
     * 【易错】
     *   - 循环条件 fast != null && fast.next != null，缺一不可。
     *   - 要求返回第一个中间结点时，循环条件改为 fast.next != null && fast.next.next != null。
     * 【复杂度】O(n)。
     */
    static ListNode findMiddle(ListNode head) {
        ListNode slow = head;
        ListNode fast = head;
        while (fast != null && fast.next != null) {
            slow = slow.next;
            fast = fast.next.next;
        }
        return slow;
    }

    /**
     * 【题型】删除链表中所有值为 value 的结点。
     * 【思路】dummy 哑结点 + prev/cur 双指针，统一处理头结点被删的情况。
     * 【易错】
     *   - 不用 dummy 时，删除头结点要单独写分支。
     *   - 删除后 cur 不要再后移，否则会跳过一个结点。
     * 【复杂度】O(n)。
     */
    static ListNode deleteValue(ListNode head, int value) {
        ListNode dummy = new ListNode(0);
        dummy.next = head;
        ListNode prev = dummy;
        ListNode cur = head;
        while (cur != null) {
            if (cur.val == value) {
                prev.next = cur.next;
                cur = cur.next;
            } else {
                prev = cur;
                cur = cur.next;
            }
        }
        return dummy.next;
    }

    // ==================================================================
    // 5. 二叉树（二叉搜索树）
    // ==================================================================

    /**
     * 二叉树结点。
     */
    static class TreeNode {
        int val;
        TreeNode left;
        TreeNode right;

        TreeNode(int val) {
            this.val = val;
        }
    }

    /**
     * 【题型】向二叉搜索树插入一个值。
     * 【思路】小值往左、大值往右，遇到 null 就挂上新结点。
     * 【易错】
     *   - 重复值要明确策略（忽略 / 放右边 / 计数），考试题没说的话选一种并注释。
     *   - 返回根结点，否则递归插入的结果会丢。
     * 【复杂度】平均 O(log n)，最坏 O(n)（退化成链表）。
     */
    static TreeNode insertBST(TreeNode root, int value) {
        if (root == null) {
            return new TreeNode(value);
        }
        if (value < root.val) {
            root.left = insertBST(root.left, value);
        } else if (value > root.val) {
            root.right = insertBST(root.right, value);
        }
        return root;
    }

    /**
     * 【题型】中序遍历（左 -> 根 -> 右）。
     * 【用途】二叉搜索树的中序遍历是升序序列。
     * 【复杂度】O(n)。
     */
    static void inorder(TreeNode root) {
        if (root == null) {
            return;
        }
        inorder(root.left);
        System.out.print(root.val + " ");
        inorder(root.right);
    }

    /** 【题型】前序遍历（根 -> 左 -> 右），可用于复制树、打印结构。 */
    static void preorder(TreeNode root) {
        if (root == null) {
            return;
        }
        System.out.print(root.val + " ");
        preorder(root.left);
        preorder(root.right);
    }

    /** 【题型】后序遍历（左 -> 右 -> 根），可用于释放树、计算子树结果。 */
    static void postorder(TreeNode root) {
        if (root == null) {
            return;
        }
        postorder(root.left);
        postorder(root.right);
        System.out.print(root.val + " ");
    }

    /**
     * 【题型】求二叉树高度（空树高度为 0）。
     * 【思路】1 + max(左子树高度, 右子树高度)。
     * 【易错】空树返回 0 还是 -1，要看题目定义；本模板按「结点层数」算，空树为 0。
     * 【复杂度】O(n)。
     */
    static int height(TreeNode root) {
        if (root == null) {
            return 0;
        }
        return 1 + Math.max(height(root.left), height(root.right));
    }

    /**
     * 【题型】统计叶子结点个数。
     * 【思路】左右都为空就是叶子；否则递归累加左右子树的叶子数。
     * 【易错】只判断 root.left == null 不够，必须左右都为空。
     * 【复杂度】O(n)。
     */
    static int countLeaves(TreeNode root) {
        if (root == null) {
            return 0;
        }
        if (root.left == null && root.right == null) {
            return 1;
        }
        return countLeaves(root.left) + countLeaves(root.right);
    }

    // ==================================================================
    // 6. HashMap 词频统计
    // ==================================================================

    /**
     * 【题型】统计一段文本中每个单词出现的次数。
     * 【思路】split 拆词，HashMap 累加；getOrDefault 一行完成「取旧值 +1」。
     * 【易错】
     *   - 单词大小写、标点要先统一处理，否则 "Java" 和 "java" 会算两个。
     *   - 遍历 Map 用 entrySet，同时拿 key 和 value。
     * 【复杂度】O(n)。
     */
    static void countWords(String text) {
        String[] words = text.toLowerCase().split("\\s+");
        java.util.Map<String, Integer> map = new java.util.HashMap<>();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            map.put(word, map.getOrDefault(word, 0) + 1);
        }
        for (java.util.Map.Entry<String, Integer> entry : map.entrySet()) {
            System.out.println(entry.getKey() + " : " + entry.getValue());
        }
    }

    // ==================================================================
    // 7. 堆求 Top-K
    // ==================================================================

    /**
     * 【题型】求数组中最大的 K 个元素。
     * 【思路】维护一个大小为 K 的小顶堆：堆顶是当前 K 个里最小的，
     *         新元素比堆顶大就替换堆顶。遍历完，堆里就是最大的 K 个。
     * 【步骤】
     *   1. PriorityQueue 默认是小顶堆。
     *   2. 前 K 个直接入堆。
     *   3. 从第 K+1 个开始：若大于堆顶，poll 后 offer。
     *   4. 把堆中元素导出。
     * 【易错】
     *   - 求最大 K 个用小顶堆，求最小 K 个用大顶堆，别弄反。
     *   - K 大于数组长度时要取 min，或直接返回全部。
     * 【复杂度】时间 O(n log k)，空间 O(k)。
     */
    static java.util.List<Integer> topK(int[] nums, int k) {
        java.util.PriorityQueue<Integer> heap = new java.util.PriorityQueue<>();
        for (int num : nums) {
            if (heap.size() < k) {
                heap.offer(num);
            } else if (num > heap.peek()) {
                heap.poll();
                heap.offer(num);
            }
        }
        java.util.List<Integer> result = new java.util.ArrayList<>(heap);
        result.sort(java.util.Collections.reverseOrder());
        return result;
    }
}
