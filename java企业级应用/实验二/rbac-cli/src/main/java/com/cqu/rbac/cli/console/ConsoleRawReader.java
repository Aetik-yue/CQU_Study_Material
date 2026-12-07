package com.cqu.rbac.cli.console;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;

/**
 * Windows 控制台原始模式密码读取：逐键读取并回显 {@code *}（退格删除），回车结束。
 * <p>与常见软件（sudo / git / ssh）的密码输入逻辑一致。实现方式：通过 JNA 调
 * {@code GetStdHandle/GetConsoleMode/SetConsoleMode}，关闭
 * {@code ENABLE_LINE_INPUT}（逐键送达）与 {@code ENABLE_ECHO_INPUT}（不让终端回显明文），
 * 由程序自己输出星号；保留 {@code ENABLE_PROCESSED_INPUT} 使 Ctrl+C 仍能中断程序。</p>
 * <p>不可用时（非 Windows / JNA 加载失败 / 非真实控制台 / 模式设置失败）返回 {@code null}，
 * 且不消费任何输入，由调用方回退到 {@code Console.readPassword}。</p>
 */
final class ConsoleRawReader {

    private static final int STD_INPUT_HANDLE = -10;
    private static final int ENABLE_PROCESSED_INPUT = 0x0001;
    private static final int ENABLE_LINE_INPUT = 0x0002;
    private static final int ENABLE_ECHO_INPUT = 0x0004;

    /** kernel32 最小接口（仅控制台模式相关） */
    private interface Kernel32 extends Library {
        Pointer GetStdHandle(int nStdHandle);

        boolean GetConsoleMode(Pointer hConsoleHandle, IntByReference lpMode);

        boolean SetConsoleMode(Pointer hConsoleHandle, int dwMode);
    }

    private static volatile Kernel32 kernel32;
    private static volatile boolean loadFailed;

    private ConsoleRawReader() {
    }

    /**
     * 以原始模式读取密码（打印提示语 + 逐键星号）。
     *
     * @param prompt 提示语（含缩进与着色，原样打印）
     * @param out    输出流
     * @return 密码原文；当前环境不支持原始模式时返回 {@code null}（未消费输入）
     * @throws InputClosedException 输入流结束
     */
    static String read(String prompt, PrintStream out) {
        Kernel32 k = kernel32();
        if (k == null || !isWindows()) {
            return null;
        }
        Pointer handle;
        IntByReference modeRef = new IntByReference();
        try {
            handle = k.GetStdHandle(STD_INPUT_HANDLE);
            if (handle == null || !k.GetConsoleMode(handle, modeRef)) {
                return null;
            }
        } catch (Throwable e) {
            loadFailed = true;
            return null;
        }
        int oldMode = modeRef.getValue();
        int rawMode = (oldMode & ~(ENABLE_LINE_INPUT | ENABLE_ECHO_INPUT)) | ENABLE_PROCESSED_INPUT;
        try {
            if (!k.SetConsoleMode(handle, rawMode)) {
                return null;
            }
        } catch (Throwable e) {
            return null;
        }

        StringBuilder value = new StringBuilder();
        try {
            out.print(prompt);
            out.flush();
            Charset charset = Charset.forName(System.getProperty("stdin.encoding", "UTF-8"));
            ByteArrayOutputStream pending = new ByteArrayOutputStream(8);
            while (true) {
                // 直接按字节读共享的 System.in（无独立预读缓冲，避免吞掉后续输入）；
                // 非 ASCII 字节先聚块，遇到 ASCII 控制字节时再按编码整体解码
                int b = System.in.read();
                if (b < 0) {
                    flushPending(pending, charset, value, out);
                    throw new InputClosedException();
                }
                if (b == '\r' || b == '\n') {
                    flushPending(pending, charset, value, out);
                    break;
                }
                if (b == '\b' || b == 127) {
                    if (value.length() > 0) {
                        value.deleteCharAt(value.length() - 1);
                        out.print("\b \b");
                        out.flush();
                    }
                    continue;
                }
                if (b < 0x20) {
                    continue; // 忽略其余控制键
                }
                if (b < 0x80) {
                    value.append((char) b);
                    out.print('*');
                    out.flush();
                } else {
                    pending.write(b);
                }
            }
            out.println();
            return value.toString();
        } catch (InputClosedException e) {
            out.println();
            throw e;
        } catch (IOException e) {
            return null; // 读取异常：交回上层回退（模式已在 finally 恢复）
        } finally {
            try {
                k.SetConsoleMode(handle, oldMode);
            } catch (Throwable ignored) {
                // 恢复失败不影响流程（下一次输入仍可正常读取）
            }
        }
    }

    /** 把已聚集的非 ASCII 字节块解码为字符并回显星号（每个字符一颗星） */
    private static void flushPending(ByteArrayOutputStream pending, Charset charset,
                                     StringBuilder value, PrintStream out) {
        if (pending.size() == 0) {
            return;
        }
        String decoded = new String(pending.toByteArray(), charset);
        pending.reset();
        for (int i = 0; i < decoded.length(); i++) {
            value.append(decoded.charAt(i));
            out.print('*');
        }
        out.flush();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static Kernel32 kernel32() {
        if (loadFailed) {
            return null;
        }
        if (kernel32 == null) {
            synchronized (ConsoleRawReader.class) {
                if (kernel32 == null && !loadFailed) {
                    try {
                        kernel32 = Native.load("kernel32", Kernel32.class);
                    } catch (Throwable e) {
                        loadFailed = true;
                        return null;
                    }
                }
            }
        }
        return kernel32;
    }
}
