/**
 * Copyright 2026 Chen Li
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.richardmz.bplustree;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class RandomTest
{
    private static BPlusTree<Integer, String> tree;

    // ===== 共享统计状态（线程安全） =====
    private static final AtomicLong actionCount1 = new AtomicLong();
    private static final AtomicLong actionCount2 = new AtomicLong();
    private static final AtomicLong actionCount3 = new AtomicLong();
    private static final AtomicLong actionCount4 = new AtomicLong();
    private static final AtomicLong actionCount5 = new AtomicLong();
    private static final AtomicLong actionCount6 = new AtomicLong();
    private static final AtomicLong validationPassed = new AtomicLong();
    private static final AtomicLong validationFailed = new AtomicLong();
    private static final AtomicLong deletionFailed = new AtomicLong();
    private static final AtomicLong wrongDeletionCount = new AtomicLong();

    private static final AtomicBoolean running = new AtomicBoolean(true);
    private static final AtomicBoolean workerDone = new AtomicBoolean(false);
    private static final AtomicBoolean workerCrashed = new AtomicBoolean(false);

    // 保证刷新线程与主线程输出不交错
    private static final Object PRINT_LOCK = new Object();

    public static void main(String[] args) throws Exception
    {
        Thread worker = new Thread(RandomTest::runTests, "test-worker");
        Thread refresher = new Thread(RandomTest::refreshStats, "stats-refresher");

        // 为工作线程单独绑定异常处理器，监测其异常退出
        worker.setUncaughtExceptionHandler((t, e) ->
        {
            workerCrashed.set(true);
            synchronized (PRINT_LOCK)
            {
                System.out.print("\r\u001B[2K"); // 清掉当前刷新行
                System.err.println("线程[" + t.getName() + "]异常退出: " + e);
                e.printStackTrace();
            }
            // 在此可扩展：告警、重启测试、置位全局失败标记等
        });

        // 兜底：任何线程的未捕获异常
        Thread.setDefaultUncaughtExceptionHandler((t, e) ->
        {
            synchronized (PRINT_LOCK)
            {
                System.err.println("\n[未捕获异常] " + t.getName() + ": " + e);
                e.printStackTrace();
            }
        });

        // 设为守护线程：主线程退出时不会挂住 JVM
        worker.setDaemon(true);
        refresher.setDaemon(true);

        worker.start();
        refresher.start();

        System.out.println("测试运行中，按回车键退出...");
        System.in.read();   // 阻塞等待用户输入

        // ===== 协作退出 =====
        running.set(false);
        worker.interrupt();
        refresher.interrupt();
        worker.join(2000);
        refresher.join(2000);

        synchronized (PRINT_LOCK)
        {
            System.out.println();
            System.out.println("已退出。最终统计 -> " + statsLine());
        }
    }

    // ===== 测试逻辑占位：替换为真实测试 =====
    private static void runTests()
    {
        final int degree = 4;
        final int n = 100000;
        try
        {
            tree = new BPlusTree<>(degree);


            // 1. 顺序插入 1..n（目的：触发最右路径连续分裂，叶子占用率低（诊断分裂策略））

            for (int i = 1; i <= n; i++)
            {
                tree.insert(i, "v" + i);
                actionCount1.incrementAndGet();
            }
            validateAndCount();


            // 2. 随机删除 50%（目的：触发大量借调/合并）

            List<Integer> keys = new ArrayList<>();
            for (int i = 1; i <= n; i++)
            {
                keys.add(i);
            }

            // 固定种子，失败可复现。
            Random random1 = new Random(202612141L);
            java.util.Collections.shuffle(keys, random1);

            boolean[] deleted = new boolean[n + 1];
            int remaining = n / 2;

            for (int i = 0; i < keys.size() / 2; i++)
            {
                int key = keys.get(i);
                tree.delete(key);
                actionCount2.incrementAndGet();
                deleted[key] = true;
                remaining--;

                if (remaining > 0)
                {
                    validateAndCount();
                }

                // 抽查：已删除 key 不可搜，未删除 key 可搜。
                if (search(tree, key))
                {
                    deletionFailed.getAndIncrement();
                }
                for (int k = 1; k <= n; k++)
                {
                    if (!deleted[k])
                    {
                        if (!search(tree, k))
                        {
                            wrongDeletionCount.incrementAndGet();
                        }
                    }
                }
            }

            // 3. 随机重新插入被删的 key（目的：触发分裂与合并交替）

            List<Integer> deletedKeys = new ArrayList<>(keys.subList(0, n / 2));
            // 固定种子，失败可复现。
            Random random2 = new Random(202612142L);
            java.util.Collections.shuffle(deletedKeys, random2);
            for (int key : deletedKeys)
            {
                tree.insert(key, "v" + key);
                actionCount3.incrementAndGet();
                deleted[key] = false;
            }
            validateAndCount();


            // 4. 删除到只剩 10%（目的：触发多级根合并、树高下降）

            List<Integer> keys2 = new ArrayList<>();
            for (int i = 1; i <= n; i++)
            {
                keys2.add(i);
            }

            // 固定种子，失败可复现。
            Random random3 = new Random(202612143L);
            java.util.Collections.shuffle(keys2, random3);

            int remaining2 = n * 9 / 10;

            int i = 0;

            for (; i < keys2.size() * 9 / 10; i++)
            {
                int key = keys2.get(i);
                tree.delete(key);
                actionCount4.incrementAndGet();
                deleted[key] = true;
                remaining2--;

                if (remaining2 > 0)
                {
                    validateAndCount();
                }

                // 抽查：已删除 key 不可搜，未删除 key 可搜。
                if (search(tree, key))
                {
                    deletionFailed.getAndIncrement();
                }
                for (int k = 1; k <= n; k++)
                {
                    if (!deleted[k])
                    {
                        if (!search(tree, k))
                        {
                            wrongDeletionCount.incrementAndGet();
                        }
                    }
                }
            }


            // 5. 删除全部（目的：验证空树/单根叶子边界）

            for (; i < keys2.size(); i++)
            {
                int key = keys2.get(i);
                tree.delete(key);
                actionCount5.incrementAndGet();
                deleted[key] = true;

                // 抽查：已删除 key 不可搜，未删除 key 可搜。
                if (search(tree, key))
                {
                    deletionFailed.getAndIncrement();
                }
                for (int k = 1; k <= n; k++)
                {
                    if (!deleted[k])
                    {
                        if (!search(tree, k))
                        {
                            wrongDeletionCount.incrementAndGet();
                        }
                    }
                }
            }
            validateAndCount();


            // 6. 重复删除已删 key / 删除不存在 key（目的：验证幂等与异常路径）

            List<Integer> keys3 = new ArrayList<>();
            for (int j = 1; j <= n * 2; j++)
            {
                keys3.add(j);
            }

            // 固定种子，失败可复现。
            Random random4 = new Random(202612144L);
            java.util.Collections.shuffle(keys3, random4);

            for (int key : keys3)
            {
                tree.delete(key);
                actionCount6.incrementAndGet();
            }
            validateAndCount();
        }
        catch (DegreeTooSmallException e)
        {
            Thread.currentThread().interrupt();
        }
        catch (KeyConflictException ignored)
        {
            // exception ignored
        }
        finally
        {
            workerDone.set(true);
        }
    }

    /**
     * 快速冒烟测试（每次提交都跑）
     */
    private static void test(int n)
    {

    }

    // ---------------------------------------------------------------------
    // 帮助方法
    // ---------------------------------------------------------------------

    private static void printDeletedCount()
    {

    }

    private static boolean search(BPlusTree<Integer, String> tree, Integer key)
    {
        String result = tree.search(key);
        // 假设 search 返回 V；非 null 即找到。
        return result != null;
    }

    private static void validateAndCount()
    {
        if (tree.validate())
        {
            validationPassed.incrementAndGet();
        }
        else
        {
            validationFailed.incrementAndGet();
        }
    }


    // ===== 每秒刷新统计，覆盖旧信息 =====
    private static void refreshStats()
    {
        while (running.get())
        {
            synchronized (PRINT_LOCK)
            {
                // \r 回到行首，\u001B[2K 清除整行，实现原地覆盖
                System.out.print("\r\u001B[2K" + statsLine());
                System.out.flush();
            }
            try
            {
                Thread.sleep(1000);
            }
            catch (InterruptedException e)
            {
                return;
            }
        }
    }

    private static String statsLine()
    {
        long a1 = actionCount1.get(), a2 = actionCount2.get(), a3 = actionCount3.get(), a4 = actionCount4.get(),
                a5 = actionCount5.get(),  a6 = actionCount6.get(), p = validationPassed.get(), f = validationFailed.get(),
                df = deletionFailed.get(), wd = wrongDeletionCount.get();
        String state = workerDone.get()
                ? (workerCrashed.get() ? "[测试线程崩溃]" : "[测试已完成]")
                : "[运行中]";
        return String.format("测试统计 | 操作1总数=%d 操作2总数=%d 操作3总数=%d 操作4总数=%d 操作5总数=%d 操作6总数=%d 验证通过=%d 验证失败=%d 删除失败数=%d 错删数=%d %s",
                a1, a2, a3, a4, a5, a6, p, f, df, wd, state);
    }

    static void manipulateTree()
    {
        Random rnd = new Random();
        int oneOrTwo = rnd.nextInt(1, 4);
        switch (oneOrTwo)
        {
            case 1:
            case 2:
//                bPlusTree3.insert();
                break;
            case 3:
//                bPlusTree3.delete();
                break;
        }
    }
}
