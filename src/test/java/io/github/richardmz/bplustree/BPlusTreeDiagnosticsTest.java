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

import java.util.*;

class BPlusTreeDiagnosticsTest
{
    private static Logger logger;

    // ---------------------------------------------------------------------
    // 1. 删除再平衡边界测试：借调 / 合并 / 根降低
    // ---------------------------------------------------------------------

    static void deleteBoundaryBorrowAndMerge() throws DegreeTooSmallException, KeyConflictException
    {
        logger.infoBreakLine();
        logger.info("测试 - 删除边界：连续删除触发左右借调、兄弟最小合并、根降低");

        final int degree = 4;
        final int n = 40;
        BPlusTree<Integer, String> tree = new BPlusTree<>(degree);

        for (int i = 1; i <= n; i++)
        {
            tree.insert(i, "v" + i);
        }
        tree.validate();

//        tree.printTree();

        // 这个删除顺序会反复制造下溢，覆盖左兄弟借、右兄弟借、左右都最小合并、
        // 父节点 key 很少以及最后根合并等路径。
        int[] deleteOrder = {
                20, 10, 30, 5, 15, 25, 35, 2, 7, 12,
                17, 22, 27, 32, 37, 1, 3, 4, 6, 8,
                9, 11, 13, 14, 16, 18, 19, 21, 23, 24,
                26, 28, 29, 31, 33, 34, 36, 38, 39, 40
        };

        boolean[] deleted = new boolean[n + 1];
        int remaining = n;

        for (int key : deleteOrder)
        {
//            logger.info("删除节点 key: " + key);

            tree.delete(key);
            deleted[key] = true;
            remaining--;

            if (remaining > 0)
            {
                tree.validate();
            }
//            tree.printTree();

            for (int k = 1; k <= n; k++)
            {
                if (!(!deleted[k] == search(tree, k)))
                {
                    logger.error("key=" + k + " deleted=" + deleted[k] + " 但 search 结果不一致");
                }
            }
        }

        for (int k = 1; k <= n; k++)
        {
            if (search(tree, k))
            {
                logger.error("全部删除后 key=" + k + " 仍可被搜索到");
            }
        }
    }

    static void deleteBoundaryRandomStress() throws DegreeTooSmallException, KeyConflictException
    {
        logger.infoBreakLine();
        logger.info("测试 - 删除边界：小 degree 随机删除压力，覆盖内部节点借调/合并");

        final int degree = 3;
        final int n = 150;
        BPlusTree<Integer, String> tree = new BPlusTree<>(degree);

        for (int i = 1; i <= n; i++)
        {
            tree.insert(i, "v" + i);
        }
        tree.validate();
//        tree.printTree();

        List<Integer> keys = new ArrayList<>();
        for (int i = 1; i <= n; i++)
        {
            keys.add(i);
        }

        // 固定种子，失败可复现。
        Random random = new Random(20240601L);
        java.util.Collections.shuffle(keys, random);

        boolean[] deleted = new boolean[n + 1];
        int remaining = n;

        for (int key : keys)
        {
//            logger.info("删除节点 key: " + key);

            tree.delete(key);
            deleted[key] = true;
            remaining--;

            if (remaining > 0)
            {
                tree.validate();
            }
//            tree.printTree();

            // 抽查：已删除 key 不可搜，未删除 key 可搜。
            if (search(tree, key))
            {
                logger.error("已删除 key=" + key + " 仍可搜索");
            }
            for (int k = 1; k <= n; k++)
            {
                if (!deleted[k])
                {
                    if (!search(tree, k))
                    {
                        logger.error("未删除 key=" + k + " 搜索不到");
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // 2. 分裂策略诊断：一满就分裂导致低占用率
    // ---------------------------------------------------------------------

    static void splitPolicyImmediateSplitDiagnostics() throws KeyConflictException, DegreeTooSmallException
    {
        logger.infoBreakLine();
        logger.info("测试 - 分裂策略诊断：degree=4 升序插入后的叶子键数分布");

        final int degree = 4;
        final int n = 100;
        BPlusTree<Integer, String> tree = new BPlusTree<>(degree);

        for (int i = 1; i <= n; i++)
        {
            tree.insert(i, "v" + i);
        }
        tree.validate();

        List<Integer> leafKeyCounts = leafKeyCounts(tree);
        if (leafKeyCounts.isEmpty())
        {
            logger.error("无法读取 root/children/keys，跳过占用率诊断");
        }

        logger.info("degree=4 升序插入 " + n + " 个键后的叶子键数: " + leafKeyCounts);

        long lowOccupancy = leafKeyCounts.stream()
                .filter(c -> c <= degree / 2)
                .count();

        logger.info("占用 <= degree/2 的叶子数: " + lowOccupancy + "/" + leafKeyCounts.size());

        // 正确性断言：任何节点都不能超过 degree。
        if (!leafKeyCounts.stream().allMatch(c -> c <= degree))
        {
            logger.error("存在叶子节点键数超过 degree: " + leafKeyCounts);
        }

        // 诊断性提示：即时分裂策略通常会产生大量 degree/2 左右占用率的叶子。
        // 这里不强制失败，因为“利用率低”是设计商榷，不是结构错误。
        if (lowOccupancy * 2 >= leafKeyCounts.size())
        {
            logger.info("诊断：超过一半叶子节点占用率 <= degree/2，符合“一满即分裂”的低利用率特征。");
        }
    }

    static void splitPolicyAscendingVsRandomLeafCount() throws DegreeTooSmallException, KeyConflictException
    {
        logger.infoBreakLine();
        logger.info("测试 - 分裂策略诊断：升序插入 vs 随机插入的叶子数量对比");

        final int degree = 4;
        final int n = 200;

        BPlusTree<Integer, String> ascTree = new BPlusTree<>(degree);
        for (int i = 1; i <= n; i++)
        {
            ascTree.insert(i, "v" + i);
        }
        ascTree.validate();

        List<Integer> randomKeys = new ArrayList<>();
        for (int i = 1; i <= n; i++)
        {
            randomKeys.add(i);
        }
        java.util.Collections.shuffle(randomKeys, new Random(42L));

        BPlusTree<Integer, String> randomTree = new BPlusTree<>(degree);
        for (int key : randomKeys)
        {
            randomTree.insert(key, "v" + key);
        }
        randomTree.validate();

        List<Integer> ascCounts = leafKeyCounts(ascTree);
        List<Integer> randomCounts = leafKeyCounts(randomTree);

        logger.info("升序插入叶子数: " + ascCounts.size() + ", 键数分布: " + ascCounts);
        logger.info("随机插入叶子数: " + randomCounts.size() + ", 键数分布: " + randomCounts);
    }

    // ---------------------------------------------------------------------
    // 帮助方法
    // ---------------------------------------------------------------------

    private static boolean search(BPlusTree<Integer, String> tree, Integer key)
    {
        String result = tree.search(key);
        // 假设 search 返回 V；非 null 即找到。
        return result != null;
    }

    // ---------------------------------------------------------------------
    // 读取叶子节点键数：用于诊断分裂策略
    // ---------------------------------------------------------------------

    private static List<Integer> leafKeyCounts(BPlusTree<Integer, String> tree)
    {
        List<Integer> result = new ArrayList<>();

        Node<Integer> root = tree.root;

        collectLeafKeyCounts(root, result);
        return result;
    }

    private static void collectLeafKeyCounts(Node<Integer> node, List<Integer> result)
    {
        if (node == null)
        {
            return;
        }

        if (!node.isLeaf())
        {
            List<Node<Integer>> children = ((InternalNode<Integer>)node).children;
            if (children != null)
            {
                if (!children.isEmpty())
                {
                    for (Node<Integer> child : children)
                    {
                        collectLeafKeyCounts(child, result);
                    }
                    return;
                }
            }
        }

        result.add(node.keys.size());
    }


    // start tests ===

    public static void main(String[] args) throws KeyConflictException, DegreeTooSmallException
    {
        System.setErr(System.out);
        logger = Logger.getInstance(Logger.Level.INFO);
        logger.start();

        try
        {
            deleteBoundaryBorrowAndMerge();
            deleteBoundaryRandomStress();
            splitPolicyImmediateSplitDiagnostics();
            splitPolicyAscendingVsRandomLeafCount();
        }
        finally
        {
            // waiting for the logger to complete output
            try
            {
                Thread.sleep(20);
            }
            catch (InterruptedException ignored)
            {
            }

            logger.stop();
        }
    }
}