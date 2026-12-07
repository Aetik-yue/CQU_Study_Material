/**
 * 文件：StringTemplates.java
 * 模块：04 字符串处理
 * 适用题型：回文判断、反转、字符统计、单词计数、子串出现次数、异位词、
 *           字符串压缩、最长公共前缀、首字母大写、去空格、第一个不重复字符、
 *           == 与 equals 的区别。
 * 编译：javac -encoding UTF-8 StringTemplates.java
 * 运行：java StringTemplates
 *
 * 通用套路：
 *   1. 需要频繁修改字符串 -> StringBuilder。
 *   2. 需要按下标访问 -> toCharArray()。
 *   3. 需要计数 -> int[26] / int[256] / HashMap。
 */
public class StringTemplates {

    public static void main(String[] args) {
        System.out.println("=== 1. 回文判断 ===");
        System.out.println(isPalindrome("A man, a plan, a canal: Panama"));
        System.out.println(isPalindrome("hello"));

        System.out.println("\n=== 2. 反转字符串 ===");
        System.out.println(reverse("hello"));
        System.out.println(reverseByCharArray("hello"));

        System.out.println("\n=== 3. 统计字符 ===");
        System.out.println("'l' 出现次数 = " + countChar("hello world", 'l'));

        System.out.println("\n=== 4. 统计每个字符 ===");
        countEachChar("hello");

        System.out.println("\n=== 5. 单词计数 ===");
        System.out.println("单词数 = " + countWords("  Java is  fun  "));

        System.out.println("\n=== 6. 子串出现次数 ===");
        System.out.println("ab 出现次数 = " + substringCount("ababab", "ab"));

        System.out.println("\n=== 7. 异位词判断 ===");
        System.out.println(isAnagram("listen", "silent"));

        System.out.println("\n=== 8. 字符串压缩 ===");
        System.out.println(compress("aaabbc"));
        System.out.println(compress("abc"));

        System.out.println("\n=== 9. 最长公共前缀 ===");
        System.out.println(longestCommonPrefix(new String[]{"flower", "flow", "flight"}));

        System.out.println("\n=== 10. 首字母大写 ===");
        System.out.println(capitalizeWords("hello java world"));

        System.out.println("\n=== 11. 去空格 ===");
        System.out.println("[" + removeSpaces(" a b  c ") + "]");

        System.out.println("\n=== 12. 第一个不重复字符 ===");
        System.out.println(firstNonRepeating("aabbcdd"));

        System.out.println("\n=== 13. StringBuilder 拼接 ===");
        System.out.println(joinWithComma(new String[]{"Java", "Spring", "JDBC"}));

        System.out.println("\n=== 14. == 与 equals ===");
        equalsDemo();
    }

    /**
     * 【题型】判断回文串（忽略大小写和非字母数字）。
     * 【思路】双指针：left 从头、right 从尾，跳过非字母数字，比较字符。
     * 【步骤】
     *   1. left = 0，right = length-1。
     *   2. left 跳过非字母数字；right 同样处理。
     *   3. 比较 toLowerCase 后的字符，不同返回 false。
     *   4. 相遇则返回 true。
     * 【易错】
     *   - 不统一大小写，"Aa" 会判错。
     *   - 不跳过标点空格，"A man, a plan" 会判错。
     *   - 空串按回文处理（返回 true）。
     * 【复杂度】时间 O(n)，空间 O(1)。
     */
    static boolean isPalindrome(String s) {
        if (s == null || s.length() <= 1) {
            return true;
        }
        int left = 0;
        int right = s.length() - 1;
        while (left < right) {
            while (left < right && !Character.isLetterOrDigit(s.charAt(left))) {
                left++;
            }
            while (left < right && !Character.isLetterOrDigit(s.charAt(right))) {
                right--;
            }
            if (Character.toLowerCase(s.charAt(left)) != Character.toLowerCase(s.charAt(right))) {
                return false;
            }
            left++;
            right--;
        }
        return true;
    }

    /**
     * 【题型】反转字符串。
     * 【思路】StringBuilder.reverse() 最省事；手写版用 char[] 双指针交换。
     * 【易错】String 不可变，不能直接改 s.charAt(i)，必须转成 char[] 或 StringBuilder。
     * 【复杂度】时间 O(n)，空间 O(n)。
     */
    static String reverse(String s) {
        return new StringBuilder(s).reverse().toString();
    }

    static String reverseByCharArray(String s) {
        char[] chars = s.toCharArray();
        int i = 0, j = chars.length - 1;
        while (i < j) {
            char t = chars[i];
            chars[i] = chars[j];
            chars[j] = t;
            i++;
            j--;
        }
        return new String(chars);
    }

    /**
     * 【题型】统计某个字符出现次数。
     * 【思路】一次遍历，相等就累加。
     * 【易错】字符比较用 ==（char 是基本类型），字符串比较才用 equals。
     * 【复杂度】O(n)。
     */
    static int countChar(String s, char target) {
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }

    /**
     * 【题型】统计每个字符出现次数（区分大小写）。
     * 【思路】ASCII 字符用 int[256] 当下标；中文等 Unicode 字符用 HashMap。
     * 【步骤】
     *   1. 遍历字符串，count[c]++。
     *   2. 再遍历 0~255，输出次数大于 0 的字符。
     * 【易错】
     *   - 直接用 int[26] 只能处理小写字母，遇到大写或数字会越界。
     *   - 输出顺序是字符编码顺序，不是首次出现顺序；要保序用 LinkedHashMap。
     * 【复杂度】时间 O(n+256)，空间 O(256)。
     */
    static void countEachChar(String s) {
        int[] count = new int[256];
        for (int i = 0; i < s.length(); i++) {
            count[s.charAt(i)]++;
        }
        for (int i = 0; i < count.length; i++) {
            if (count[i] > 0) {
                System.out.println((char) i + " : " + count[i]);
            }
        }
    }

    /**
     * 【题型】统计单词个数（单词之间可能有多个空格）。
     * 【思路】trim 去掉首尾空白，再用正则 \\s+ 按任意空白拆分。
     * 【步骤】
     *   1. 空串或全空白返回 0。
     *   2. trim().split("\\s+")。
     *   3. 返回数组长度。
     * 【易错】
     *   - 直接 split(" ") 遇到连续空格会产生空串。
     *   - 不 trim，首尾空格也会产生空串。
     * 【复杂度】O(n)。
     */
    static int countWords(String s) {
        if (s == null || s.trim().isEmpty()) {
            return 0;
        }
        return s.trim().split("\\s+").length;
    }

    /**
     * 【题型】统计子串出现次数（不重叠）。
     * 【思路】indexOf 找到第一处后，从 idx + sub.length() 继续找。
     * 【步骤】
     *   1. count = 0，idx = s.indexOf(sub)。
     *   2. while (idx != -1)：count++；idx = s.indexOf(sub, idx + sub.length())。
     * 【易错】
     *   - 从 idx + 1 继续会导致重叠计数（如 "aaa" 找 "aa" 会算 2 次）。
     *   - sub 为空串会死循环，必须先判断。
     * 【复杂度】O(n×m) 最坏。
     */
    static int substringCount(String s, String sub) {
        if (s == null || sub == null || sub.isEmpty()) {
            return 0;
        }
        int count = 0;
        int idx = s.indexOf(sub);
        while (idx != -1) {
            count++;
            idx = s.indexOf(sub, idx + sub.length());
        }
        return count;
    }

    /**
     * 【题型】判断两个字符串是否互为异位词（字母相同、顺序不同）。
     * 【思路】长度不同直接 false；用 int[26] 统计第一个串，第二个串抵消。
     * 【步骤】
     *   1. 长度不同返回 false。
     *   2. 遍历 a：count[c-'a']++。
     *   3. 遍历 b：count[c-'a']--，若出现负数返回 false。
     *   4. 全部为 0 返回 true。
     * 【易错】
     *   - 只统计不抵消，会漏判 "aab" 与 "abb"。
     *   - 含非小写字母时 int[26] 越界，需要先统一处理或改用 HashMap。
     * 【复杂度】时间 O(n)，空间 O(1)（26 个格子）。
     */
    static boolean isAnagram(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int[] count = new int[26];
        for (int i = 0; i < a.length(); i++) {
            count[a.charAt(i) - 'a']++;
        }
        for (int i = 0; i < b.length(); i++) {
            int idx = b.charAt(i) - 'a';
            count[idx]--;
            if (count[idx] < 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 【题型】字符串压缩：连续相同字符写成「字符+次数」，次数为 1 可省略。
     * 【思路】一次遍历，统计当前字符连续出现次数，遇到变化就写入结果。
     * 【步骤】
     *   1. 空串直接返回。
     *   2. i 从 0 开始，j 向后找到第一个不同的位置。
     *   3. 追加 s.charAt(i)，若长度大于 1 再追加次数。
     *   4. i = j 继续。
     * 【易错】
     *   - 只在字符变化时写入，最后一组容易漏掉。
     *   - 次数为 1 时写不写 "1"，题目没规定就按常见约定省略。
     * 【复杂度】O(n)。
     */
    static String compress(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            int j = i + 1;
            while (j < s.length() && s.charAt(j) == c) {
                j++;
            }
            sb.append(c);
            int count = j - i;
            if (count > 1) {
                sb.append(count);
            }
            i = j;
        }
        return sb.toString();
    }

    /**
     * 【题型】求字符串数组的最长公共前缀。
     * 【思路】拿第一个串当基准，逐个与后面的串比较，不断缩短前缀。
     * 【步骤】
     *   1. 空数组返回 ""。
     *   2. prefix = strs[0]。
     *   3. 遍历其余串：while (!s.startsWith(prefix)) prefix = prefix.substring(0, len-1)。
     *   4. prefix 为空直接返回。
     * 【易错】
     *   - 循环里忘记判断 prefix 为空，substring 会越界。
     *   - 用两两比较法也可以，但代码更长。
     * 【复杂度】最坏 O(n×m)，m 为最短串长度。
     */
    static String longestCommonPrefix(String[] strs) {
        if (strs == null || strs.length == 0) {
            return "";
        }
        String prefix = strs[0];
        for (int i = 1; i < strs.length; i++) {
            while (!strs[i].startsWith(prefix)) {
                prefix = prefix.substring(0, prefix.length() - 1);
                if (prefix.isEmpty()) {
                    return "";
                }
            }
        }
        return prefix;
    }

    /**
     * 【题型】把每个单词的首字母大写，其余小写。
     * 【思路】按空白拆分，对每个单词处理首字符。
     * 【步骤】
     *   1. split("\\s+")。
     *   2. 每个单词：首字母 toUpperCase + 其余 toLowerCase。
     *   3. 用空格 join。
     * 【易错】
     *   - 直接 word.toUpperCase() 会把整词变大写。
     *   - 空单词要跳过。
     * 【复杂度】O(n)。
     */
    static String capitalizeWords(String s) {
        String[] words = s.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" ");
            }
            sb.append(Character.toUpperCase(word.charAt(0)))
              .append(word.substring(1).toLowerCase());
        }
        return sb.toString();
    }

    /**
     * 【题型】删除字符串中的所有空格。
     * 【思路】StringBuilder 只追加非空格字符；也可用 replace(" ", "")。
     * 【易错】trim() 只去首尾，不去中间。
     * 【复杂度】O(n)。
     */
    static String removeSpaces(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) != ' ') {
                sb.append(s.charAt(i));
            }
        }
        return sb.toString();
    }

    /**
     * 【题型】找到第一个只出现一次的字符。
     * 【思路】先统计次数，再按原字符串顺序找第一个次数为 1 的字符。
     * 【步骤】
     *   1. int[256] 统计。
     *   2. 再遍历原串，count[c] == 1 就返回。
     *   3. 都不满足返回 '\0'。
     * 【易错】
     *   - 遍历计数数组会按编码顺序返回，不是「第一个」。
     *   - 必须第二次遍历原串，才能保证顺序。
     * 【复杂度】O(n)。
     */
    static char firstNonRepeating(String s) {
        int[] count = new int[256];
        for (int i = 0; i < s.length(); i++) {
            count[s.charAt(i)]++;
        }
        for (int i = 0; i < s.length(); i++) {
            if (count[s.charAt(i)] == 1) {
                return s.charAt(i);
            }
        }
        return '\0';
    }

    /**
     * 【题型】用指定分隔符拼接字符串数组。
     * 【思路】String.join 最简；手写版用 StringBuilder 控制分隔符。
     * 【易错】最后一个元素后不要多加分隔符。
     * 【复杂度】O(n)。
     */
    static String joinWithComma(String[] arr) {
        return String.join(", ", arr);
    }

    /**
     * 【题型】== 与 equals 的区别（字符串常量池）。
     * 【思路】== 比地址，equals 比内容。
     * 【步骤】
     *   1. 字面量 "java" 在常量池，a 和 c 指向同一个对象。
     *   2. new String("java") 在堆上新造一个对象，b 地址不同。
     *   3. intern() 返回常量池中的引用。
     * 【易错】
     *   - 判断字符串内容一律用 equals，不要用 ==。
     *   - 常量池只存字面量和 intern 过的字符串。
     * 【复杂度】O(1)。
     */
    static void equalsDemo() {
        String a = "java";
        String b = new String("java");
        String c = a.intern();
        System.out.println("a == b      : " + (a == b));       // false
        System.out.println("a.equals(b) : " + a.equals(b));   // true
        System.out.println("a == c      : " + (a == c));       // true
    }
}
