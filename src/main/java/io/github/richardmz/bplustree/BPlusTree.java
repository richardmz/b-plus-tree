/**
 * Copyright 2025 Chen Li
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.richardmz.bplustree;

import org.jetbrains.annotations.Nullable;

import java.util.*;

public class BPlusTree<K extends Comparable<? super K>, V>
{
    private final Logger logger = Logger.getInstance();

    private final int degree;

    /**
     * The number of keys at least a nonroot node must have.
     */
    private final int minKeys;

    private final LeafNode<K, V> firstLeaf;

    Node<K> root;


    /**
     * Constructs an empty B+ tree with the specified degree.
     *
     * @param degree the order (degree) of the B+ tree; must be at least 3.
     * @throws DegreeTooSmallException if {@code degree} is less than 3.
     */
    public BPlusTree(int degree) throws DegreeTooSmallException
    {
        if (degree < 3)
        {
            throw new DegreeTooSmallException(degree);
        }
        else
        {
            this.degree = degree;
            this.minKeys = (degree % 2 == 0) ? (degree / 2 - 1) : ((degree + 1) / 2 - 1);
            this.root = new LeafNode<>();
            this.firstLeaf = (LeafNode<K, V>) root;
        }
    }


    // Insertion =======================================================================================================

    /**
     * Inserts the specified key-value pair into the tree.
     * If the key already exists, a {@code KeyConflictException} is thrown.
     * After insertion, the tree may be rebalanced (e.g., node splits) to maintain its properties.
     *
     * @param key the key to insert.
     * @param value the value associated with the key.
     * @throws KeyConflictException if the key is already present in the tree.
     */
    public void insert(K key, V value) throws KeyConflictException
    {
//        logger.debug("Inserting " + key);
        Node<K> newChild = insert(root, key, value);
        if (newChild != null)
        {
            // split root node, create new root node
            InternalNode<K> newRoot = new InternalNode<>();
            newRoot.keys.add(newChild.getMinKey());
            newRoot.children.add(root);
            newRoot.children.add(newChild);
            root = newRoot;
        }
    }

    private Node<K> insert(Node<K> node, K key, V value) throws KeyConflictException
    {
        if (node.isLeaf())
        {
            int pos = Collections.binarySearch(node.keys, key);
            // found
            if (pos >= 0)
            {
                throw new KeyConflictException(key.toString());
            }
            // not found
            else
            {
                LeafNode<K, V> leaf = (LeafNode<K, V>) node;
                int insertPos = -(pos + 1); // See doc of Collections.binarySearch(list, key)
                leaf.keys.add(insertPos, key);
                leaf.values.add(insertPos, value);
                // need split
                if (leaf.keys.size() == degree)
                {
                    return split(leaf);
                }
                else
                {
                    return null;
                }
            }
        }
        else // is internal
        {
            int pos = Collections.binarySearch(node.keys, key);
            // found
            if (pos >= 0)
            {
                throw new KeyConflictException(key.toString());
            }
            // not found
            else
            {
                InternalNode<K> internalNode = (InternalNode<K>) node;
                int insertPos = -(pos + 1); // See doc of Collections.binarySearch(list, key)
//                logger.debug("Keys: " + internalNode.keys);
//                debugPrintChildrenKeys(internalNode);
//                logger.debug("insertPos: " + insertPos);
//                logger.debugBreakLine();
                Node<K> child = internalNode.children.get(insertPos);
                Node<K> newChild = insert(child, key, value);
                if (newChild != null)
                {
                    internalNode.keys.add(insertPos, newChild.getMinKey());
                    internalNode.children.add(insertPos + 1, newChild);
                    if (internalNode.keys.size() == degree)
                    {
                        return split(internalNode);
                    }
                    else
                    {
                        return null;
                    }
                }
                else
                {
                    return null;
                }
            }
        }
    }

    private LeafNode<K, V> split(LeafNode<K, V> leaf)
    {
//        logger.debug("Splitting leaf, keys: " + leaf.keys);
        int medianPos = degree / 2;
        LeafNode<K, V> newLeaf = new LeafNode<>();
        newLeaf.keys.addAll(leaf.keys.subList(medianPos, leaf.keys.size()));
        newLeaf.values.addAll(leaf.values.subList(medianPos, leaf.values.size()));
        leaf.keys.subList(medianPos, leaf.keys.size()).clear();
        leaf.values.subList(medianPos, leaf.values.size()).clear();
        newLeaf.next = leaf.next;
        leaf.next = newLeaf;
        return newLeaf;
    }

    private InternalNode<K> split(InternalNode<K> internal)
    {
//        logger.debug("Splitting internal node, keys: " + internal.keys);
        int medianPos = degree / 2 + 1;
        InternalNode<K> newInternal = new InternalNode<>();
        newInternal.keys.addAll(internal.keys.subList(medianPos, internal.keys.size()));
        newInternal.children.addAll(internal.children.subList(medianPos, internal.children.size()));
        internal.keys.subList(medianPos - 1, internal.keys.size()).clear();
        internal.children.subList(medianPos, internal.children.size()).clear();
        return newInternal;
    }

    private void debugPrintChildrenKeys(InternalNode<K> node)
    {
        logger.debug("Children keys: ", false);
        for (Node<K> child : node.children)
        {
            logger.debugInline(child.keys + " ");
        }
        logger.debugInline("\n");
    }


    // Search ==========================================================================================================

    /**
     * Searches for the specified key and returns its associated value,
     * or {@code null} if the key is not found.
     *
     * @param key the key to search for.
     * @return the value associated with the key, or {@code null} if the key is not present.
     */
    @Nullable
    public V search(K key)
    {
//        logger.debug("Searching: " + key);
        return search(root, key);
    }

    @Nullable
    private V search(Node<K> node, K key)
    {
        if (node.isLeaf())
        {
            LeafNode<K, V> leaf = (LeafNode<K, V>) node;
//            logger.debug("Leaf keys: " + leaf.keys);
            int pos = Collections.binarySearch(leaf.keys, key);
//            logger.debug("Position: " + pos);
            // found
            if (pos >= 0)
            {
                return leaf.values.get(pos);
            }
            else
            {
                return null;
            }
        }
        else // is internal
        {
            InternalNode<K> internalNode = (InternalNode<K>) node;
//            logger.debug("Internal keys: " + node.keys);
            int keyPos = Collections.binarySearch(internalNode.keys, key);
            int childPos;
            // found
            if (keyPos >= 0)
            {
                childPos = keyPos + 1; // when is found in internal, childPos = keyPos + 1
            }
            else
            {
                childPos = -(keyPos + 1);
            }
//            logger.debug("Child position: " + childPos);
            return search(internalNode.children.get(childPos), key);
        }
    }

    /**
     * Returns all values associated with keys in the range {@code [lowerKey, upperKey]}.
     * Both bounds are inclusive.
     *
     * @param lowerKey the lower bound of the key range (inclusive).
     * @param upperKey the upper bound of the key range (inclusive).
     * @return a list of values whose corresponding keys fall within the specified range.
     */
    public List<V> rangeQuery(K lowerKey, K upperKey)
    {
//        logger.debug("Querying from: " + lowerKey + " to " + upperKey);
        LeafNode<K, V> leaf = firstLeaf;
        List<V> result = new ArrayList<>();
        rangeQueryInLeaf(leaf, lowerKey, upperKey, result);
        while (leaf.hasNext())
        {
            leaf = leaf.next;
            rangeQueryInLeaf(leaf, lowerKey, upperKey, result);
        }
        return result;
    }

    private void rangeQueryInLeaf(LeafNode<K, V> leaf, K lowerKey, K upperKey, List<V> result)
    {
        for (int pos = 0; pos < leaf.keys.size(); pos++)
        {
            K key = leaf.keys.get(pos);
            if (key.compareTo(lowerKey) >= 0 && key.compareTo(upperKey) <= 0)
            {
                result.add(leaf.values.get(pos));
            }
        }
    }


    // Deletion ========================================================================================================

    /**
     * Deletes the specified key and its associated value from the tree.
     * If the key is not found, the tree remains unchanged.
     * After deletion, the tree may be rebalanced to maintain its properties.
     *
     * @param key the key to delete.
     */
    public void delete(K key)
    {
//        logger.debug("Deleting: " + key);
        delete(root, key);
    }

    private boolean delete(Node<K> node, K key)
    {
        if (node.isLeaf())
        {
            LeafNode<K, V> leaf = (LeafNode<K, V>) node;
//            logger.debug("Leaf keys: " + leaf.keys);
            int keyPos = Collections.binarySearch(leaf.keys, key);
//            logger.debug("Position: " + keyPos);
            // found
            if (keyPos >= 0)
            {
                leaf.keys.remove(keyPos);
                leaf.values.remove(keyPos);
                return true;
            }
            else
            {
                return false;
            }
        }
        else // is internal
        {
            InternalNode<K> internalNode = (InternalNode<K>) node;
//            logger.debug("Internal keys: " + node.keys);
            int keyPos = Collections.binarySearch(node.keys, key);
            // found
            if (keyPos >= 0)
            {
//                logger.debug("Found in internal");
                int childPos = keyPos + 1;
//                logger.debug("Key Position: " + keyPos);
//                logger.debug("Child Position: " + childPos);
                Node<K> child = internalNode.children.get(childPos);
                delete(child, key);
                // update the key with successor
                if (child.isLeaf() && child.keys.isEmpty() && hasRightSibling(internalNode, childPos))
                {
//                    logger.info("child.getMinKey() == null, deleting: " + key);
                    Node<K> right = getRightSibling(internalNode, childPos);
                    internalNode.keys.set(keyPos, right.getMinKey());
                    internalNode.keys.remove(keyPos + 1);
                    internalNode.children.set(childPos, right);
                    internalNode.children.remove(childPos + 1);
                    // remember to update the pointer
                    ((LeafNode<K, V>) getLeftSibling(internalNode, childPos)).next = (LeafNode<K, V>) right;
                }
                else
                {
                    internalNode.keys.set(keyPos, child.getMinKey());
//                    logger.debug("internalNode.keys: " + internalNode.keys);
//                    logger.debug("internalNode.keys.size(): " + internalNode.keys.size());
//                    logger.debug("child.keys: " + child.keys);
                    // need to adjust nodes
                    if (child.keys.size() < minKeys)
                    {
                        adjustNodes(internalNode, true, child, keyPos, childPos);
//                        printTree();
                    }
                }
                return true;
            }
            // not found, try to delete from the child at the insertion point
            else
            {
                int childPos = -(keyPos + 1);
                keyPos = Math.max(childPos - 1, 0);
//                logger.debug("Key Position: " + keyPos);
//                logger.debug("Child Position: " + childPos);
                Node<K> child = internalNode.children.get(childPos);
                boolean success = delete(child, key);
                if (success)
                {
//                    logger.debug("child.keys: " + child.keys);
                    // need to adjust nodes
                    if (child.keys.size() < minKeys)
                    {
                        adjustNodes(internalNode, false, child, keyPos, childPos);
//                        printTree();
                    }
                    return true;
                }
                else
                {
                    return false;
                }
            }
        }
    }

    private void adjustNodes(InternalNode<K> parent, boolean found, Node<K> child, int keyPos, int childPos)
    {
        if (hasLeftSibling(childPos) && leftSiblingHasExtraKeys(parent, childPos))
        {
            borrowFromLeft(parent, child, keyPos, childPos);
            // update the key
            parent.keys.set(keyPos, child.getMinKey());
        }
        else if (hasRightSibling(parent, childPos) && rightSiblingHasExtraKeys(parent, childPos))
        {
            borrowFromRight(parent, child, keyPos, childPos);
        }
        else if (hasLeftSibling(childPos))
        {
            Node<K> left = mergeWithLeft(parent, child, keyPos, childPos);
            parent.keys.remove(keyPos);
            parent.children.remove(childPos);
            if (parent == root && parent.keys.isEmpty())
            {
                root = left;
            }
        }
        else if (hasRightSibling(parent, childPos))
        {
            mergeWithRight(parent, child, keyPos, childPos);
            parent.keys.remove(keyPos);
            parent.children.remove(childPos + 1);
            if (parent == root && parent.keys.isEmpty())
            {
                root = child;
            }
        }
        else
        {
            throw new IllegalStateException("Fatal Error - Should not reach here");
        }
    }

    private void borrowFromLeft(InternalNode<K> parent, Node<K> child, int keyPos, int childPos)
    {
//        logger.debug("Borrowing from left");
        Node<K> left = getLeftSibling(parent, childPos);
        if (child.isLeaf())
        {
            LeafNode<K, V> childLeaf = (LeafNode<K, V>) child;
            LeafNode<K, V> leftLeaf = (LeafNode<K, V>) left;
            childLeaf.keys.addFirst(leftLeaf.keys.get(left.keys.size() - 1));
            leftLeaf.keys.removeLast();
            childLeaf.values.addFirst(leftLeaf.values.getLast());
            leftLeaf.values.removeLast();
        }
        else // child is internal
        {
            InternalNode<K> childInternal = (InternalNode<K>) child;
            InternalNode<K> leftInternal = (InternalNode<K>) left;
            childInternal.keys.addFirst(parent.keys.get(keyPos));
            parent.keys.set(keyPos, leftInternal.keys.get(left.keys.size() - 1));
            leftInternal.keys.removeLast();
            childInternal.children.addFirst(leftInternal.children.getLast());
            leftInternal.children.removeLast();
        }
    }

    private void borrowFromRight(InternalNode<K> parent, Node<K> child, int keyPos, int childPos)
    {
//        logger.debug("Borrowing from right");
        Node<K> right = getRightSibling(parent, childPos);
//        logger.debug("right: " + right.keys);
        if (child.isLeaf())
        {
            LeafNode<K, V> childLeaf = (LeafNode<K, V>) child;
            LeafNode<K, V> rightLeaf = (LeafNode<K, V>) right;
            K borrowed = rightLeaf.keys.getFirst();
            childLeaf.keys.add(borrowed);
            rightLeaf.keys.removeFirst();
            int compareResult = borrowed.compareTo(parent.keys.get(keyPos));
            // first child borrow key from second child
            if (compareResult == 0)
            {
                // update the key
                parent.keys.set(keyPos, rightLeaf.getMinKey());
            }
            else
            {
                // update the next key
                parent.keys.set(keyPos + 1, rightLeaf.getMinKey());
            }
            childLeaf.values.add(rightLeaf.values.getFirst());
            rightLeaf.values.removeFirst();
        }
        else // child is internal
        {
            InternalNode<K> childInternal = (InternalNode<K>) child;
            InternalNode<K> rightInternal = (InternalNode<K>) right;
            K borrowed = rightInternal.keys.getFirst();
            if (parent.keys.size() == 1)
            {
                childInternal.keys.add(parent.keys.get(keyPos));
                parent.keys.set(keyPos, borrowed);
            }
            else
            {
                int compareResult = borrowed.compareTo(parent.keys.get(keyPos + 1));
                if (compareResult > 0)
                {
                    childInternal.keys.add(parent.keys.get(keyPos + 1));
                    parent.keys.set(keyPos + 1, borrowed);
                }
                else if (compareResult == 0)
                {
                    throw new IllegalStateException("Fatal Error - Should not reach here");
                }
                else
                {
                    childInternal.keys.add(parent.keys.get(keyPos));
                    parent.keys.set(keyPos, borrowed);
                }
            }
            rightInternal.keys.removeFirst();
            childInternal.children.add(rightInternal.children.getFirst());
            rightInternal.children.removeFirst();
        }
    }

    private Node<K> mergeWithLeft(InternalNode<K> parent, Node<K> child, int keyPos, int childPos)
    {
        Node<K> left = getLeftSibling(parent, childPos);
//        logger.debug(String.format("Merging child %s with left %s", child.keys, left.keys));
        if (child.isLeaf())
        {
            LeafNode<K, V> childLeaf = (LeafNode<K, V>) child;
            LeafNode<K, V> leftLeaf = (LeafNode<K, V>) left;
            leftLeaf.keys.addAll(childLeaf.keys);
            leftLeaf.values.addAll(childLeaf.values);
            leftLeaf.next = childLeaf.next; // remember to update the pointer
        }
        else // child is internal
        {
            InternalNode<K> childInternal = (InternalNode<K>) child;
            InternalNode<K> leftInternal = (InternalNode<K>) left;
            leftInternal.keys.add(parent.keys.get(keyPos));
            leftInternal.keys.addAll(childInternal.keys);
            leftInternal.children.addAll(childInternal.children);
        }
        return left;
    }

    private void mergeWithRight(InternalNode<K> parent, Node<K> child, int keyPos, int childPos)
    {
//        logger.debug("Merging with right");
        Node<K> right = getRightSibling(parent, childPos);
        if (child.isLeaf())
        {
            LeafNode<K, V> childLeaf = (LeafNode<K, V>) child;
            LeafNode<K, V> rightLeaf = (LeafNode<K, V>) right;
            childLeaf.keys.addAll(rightLeaf.keys);
            childLeaf.values.addAll(rightLeaf.values);
            childLeaf.next = rightLeaf.next; // remember to update the pointer
        }
        else // child is internal
        {
            InternalNode<K> childInternal = (InternalNode<K>) child;
            InternalNode<K> rightInternal = (InternalNode<K>) right;
            childInternal.keys.add(parent.keys.get(keyPos));
            childInternal.keys.addAll(rightInternal.keys);
            childInternal.children.addAll(rightInternal.children);
        }
    }

    private boolean leftSiblingHasExtraKeys(InternalNode<K> parent, int pos)
    {
        return hasExtraKeys(getLeftSibling(parent, pos));
    }

    private boolean rightSiblingHasExtraKeys(InternalNode<K> parent, int pos)
    {
        return hasExtraKeys(getRightSibling(parent, pos));
    }

    private boolean hasLeftSibling(int pos)
    {
        return pos > 0;
    }

    private boolean hasRightSibling(InternalNode<K> parent, int pos)
    {
        return parent.children.size() - 1 > pos;
    }

    private Node<K> getLeftSibling(InternalNode<K> parent, int pos)
    {
        return parent.children.get(pos - 1);
    }

    private Node<K> getRightSibling(InternalNode<K> parent, int pos)
    {
        return parent.children.get(pos + 1);
    }

    private boolean hasExtraKeys(Node<K> node)
    {
        return node.keys.size() > minKeys;
    }


    // Update ==========================================================================================================

    /**
     * Updates the value associated with the specified key.
     *
     * @param key the key whose value is to be updated.
     * @param value the new value to associate with the key.
     * @return {@code true} if the key was found and its value was updated;
     *         {@code false} if the key is not present in the tree.
     */
    public boolean update(K key, V value)
    {
        LeafNode<K, V> leaf = searchLeaf(root, key);
        int pos = Collections.binarySearch(leaf.keys, key);
        if (pos >= 0) // found
        {
            leaf.values.set(pos, value);
            return true;
        }
        else // not found
        {
            return false;
        }
    }

    private LeafNode<K, V> searchLeaf(Node<K> node, K key)
    {
        if (node.isLeaf())
        {
            return (LeafNode<K, V>) node;
        }
        else // is internal
        {
            InternalNode<K> internalNode = (InternalNode<K>) node;
            int keyPos = Collections.binarySearch(internalNode.keys, key);
            int childPos;
            // found
            if (keyPos >= 0)
            {
                childPos = keyPos + 1; // when is found in internal, childPos = keyPos + 1
            }
            else
            {
                childPos = -(keyPos + 1);
            }
            return searchLeaf(internalNode.children.get(childPos), key);
        }
    }


    // Other ===========================================================================================================

    /**
     * Returns the number of levels in the tree.
     * An empty tree has a level of 1.
     *
     * @return the height (number of levels) of the tree.
     */
    public int getLevel()
    {
        int level = 1;
        Node<K> node = root;
        while (!node.isLeaf())
        {
            level++;
            node = ((InternalNode<K>) node).children.getFirst();
        }
        return level;
    }


    // Validation ======================================================================================================

    /**
     * 完整的B+树结构校验入口。
     * 校验内容：
     * 1. 递归节点结构（容量、键序、父子键范围）
     * 2. 所有叶子在同一深度（平衡性）
     * 3. 叶子链表完整性（从 firstLeaf 可达所有叶子，且内部有序）
     * 4. firstLeaf 确实是树中最左侧的叶子
     */
    public boolean validate()
    {
//        logger.info("Validating ...");
        if (root == null)
        {
            logger.info("Validation failed: root is null");
            return false;
        }

        // 1. 递归校验节点结构
        if (!validate(root))
        {
            return false;
        }

        // 2. 校验所有叶子深度一致 + 3. 校验叶子链表
        if (!validateLeafDepthAndList())
        {
            return false;
        }

        // 4. 校验 firstLeaf 指向最左叶子
        if (!validateFirstLeaf())
        {
            return false;
        }

//        logger.info("Validation passed");
        return true;
    }

    /**
     * 递归校验单个节点及其子树。
     */
    public boolean validate(Node<K> node)
    {
        if (node == null)
        {
            logger.info("Validation failed: null pointer found");
            return false;
        }

        if (node.isLeaf())
        {
            return validateLeafNode((LeafNode<K, V>) node);
        }
        else
        {
            return validateInternalNode((InternalNode<K>) node);
        }
    }

    private boolean validateLeafNode(LeafNode<K, V> leaf)
    {
        // 键值数量必须一致
        if (leaf.keys.size() != leaf.values.size())
        {
            logger.info("Validation failed: leaf.keys.size() != leaf.values.size()");
            return false;
        }

        // 容量上限
        if (leaf.keys.size() >= degree)
        {
            logger.info("Validation failed: leaf.keys.size() >= degree");
            return false;
        }

        // 下界校验：非根叶子必须满足最小键数
        if (leaf != root && leaf.keys.size() < minKeys)
        {
            logger.info("Validation failed: leaf.keys.size() < minKeyArraySize");
            return false;
        }

        // 根叶子允许为空，但如果有键，也必须满足键序
        return validateKeysOrder(leaf);
    }

    private boolean validateInternalNode(InternalNode<K> internal)
    {
        // keys.size() + 1 == children.size() 是内部节点的基本结构
        if (internal.keys.size() + 1 != internal.children.size())
        {
            logger.info("Validation failed: internal.keys.size() + 1 != internal.children.size()");
            return false;
        }

        // 容量上限
        if (internal.keys.size() >= degree)
        {
            logger.info("Validation failed: internal.keys.size() >= degree");
            return false;
        }

        // 根内部节点的特殊下界：至少要有 2 个孩子（即至少 1 个键）
        if (internal == root && internal.children.size() < 2)
        {
            logger.info("Validation failed: root internal node has fewer than 2 children");
            return false;
        }

        // 非根内部节点的下界
        if (internal != root && internal.keys.size() < minKeys)
        {
            logger.info("Validation failed: internal.keys.size() < minKeyArraySize, detail: " + internal.keys);
            return false;
        }

        // 键序
        if (!validateKeysOrder(internal))
        {
            return false;
        }

        // 父子键范围
        return validateChildren(internal);
    }

    /**
     * 校验内部节点的每个孩子的最小键是否在正确的分隔区间内。
     * 对于第 i 个孩子（0-based）：
     * - 非最右孩子：child.minKey < internal.keys[i]
     * - 最右孩子：child.minKey >= internal.keys[last]
     */
    private boolean validateChildren(InternalNode<K> internal)
    {
        List<Node<K>> children = internal.children;
        List<K> keys = internal.keys;

        // 如果 keys 为空（仅可能出现在根内部节点且只有1个孩子的情况，但这种情况已被上方拦截），
        // 这里做防御性处理，避免越界。
        if (keys.isEmpty())
        {
            // 只有一个孩子且无分隔键——这在上方已被判定为非法根节点，但为安全起见仍返回 false。
            logger.info("Validation failed: internal node has no separator keys");
            return false;
        }

        for (int i = 0; i < children.size(); i++)
        {
            Node<K> child = children.get(i);
            if (child == null)
            {
                logger.info("Validation failed: null child at index " + i);
                return false;
            }

            K childMinKey = child.getMinKey();
            if (childMinKey == null)
            {
                // 空子树（理论上不应出现，防御性检查）
                logger.info("Validation failed: child.getMinKey() is null at index " + i);
                return false;
            }

            if (i == children.size() - 1)
            {
                // 最右孩子：minKey >= 最后一个分隔键
                if (childMinKey.compareTo(keys.getLast()) < 0)
                {
                    logger.info("Validation failed: rightmost child's minKey < last separator key");
                    return false;
                }
            }
            else
            {
                // 非最右孩子：minKey < 对应的分隔键
                if (childMinKey.compareTo(keys.get(i)) >= 0)
                {
                    logger.info("Validation failed: child[" + i + "].minKey >= separator key[" + i + "]");
                    return false;
                }
            }

            if (!validate(child))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * 校验节点内部键的严格递增顺序。
     */
    private boolean validateKeysOrder(Node<K> node)
    {
        for (int i = 0; i < node.keys.size() - 1; i++)
        {
            if (node.keys.get(i).compareTo(node.keys.get(i + 1)) >= 0)
            {
                logger.info("Validation failed: keys not strictly increasing at index " + i + ", keys: " + node.keys);
                return false;
            }
        }
        return true;
    }

    /**
     * 校验所有叶子在同一深度，并校验叶子链表的完整性和有序性。
     * 返回 true 表示平衡且链表正确。
     */
    private boolean validateLeafDepthAndList()
    {
        // 第一步：通过深度优先遍历，收集所有叶子的深度，并确认它们一致。
        List<Integer> leafDepths = new ArrayList<>();
        collectLeafDepths(root, 0, leafDepths);

        if (leafDepths.isEmpty())
        {
            logger.info("Validation failed: no leaves found");
            return false;
        }

        int firstDepth = leafDepths.getFirst();
        for (int depth : leafDepths)
        {
            if (depth != firstDepth)
            {
                logger.info("Validation failed: leaves are at different depths, depths=" + leafDepths);
                return false;
            }
        }

        // 第二步：从 firstLeaf 开始沿 next 链遍历，校验：
        // - 每个叶子内部键有序
        // - 相邻叶子之间键严格递增（前一个叶子的最大键 < 后一个叶子的最小键）
        // - 链表长度等于树中实际叶子数量（防止遗漏或环路）
        // - 最后一个叶子的 next 为 null
        int actualLeafCount = leafDepths.size();
        int listLeafCount = 0;

        LeafNode<K, V> current = firstLeaf;
        LeafNode<K, V> previous = null;

        while (current != null)
        {
            listLeafCount++;

            // 叶子内部键有序
            if (!validateKeysOrder(current))
            {
                logger.info("Validation failed: leaf keys not ordered in leaf: " + current.keys);
                return false;
            }

            // 叶子 keys 不能为空（非根叶子已被下界检查覆盖，但根叶子可能为空——仅当它是唯一节点时合法）
            if (current.keys.isEmpty() && current != root)
            {
                logger.info("Validation failed: non-root leaf has empty keys");
                return false;
            }

            // 相邻叶子键范围校验
            if (previous != null)
            {
                if (previous.keys.isEmpty() || current.keys.isEmpty())
                {
                    // 空叶子只可能是根叶子，而根叶子不可能出现在链表中间（除非树只有根叶子）
                    // 如果出现，说明链表结构异常
                    if (!(previous == root || current == root))
                    {
                        logger.info("Validation failed: empty leaf encountered in middle of leaf list");
                        return false;
                    }
                }
                else
                {
                    K prevMax = previous.keys.getLast();
                    K currMin = current.keys.getFirst();
                    if (prevMax.compareTo(currMin) >= 0)
                    {
                        logger.info("Validation failed: leaf list order broken between leaves, prevMax=" + prevMax + ", currMin=" + currMin);
                        return false;
                    }
                }
            }

            // 检测环路：如果链表长度超过实际叶子数，说明有环
            if (listLeafCount > actualLeafCount)
            {
                logger.info("Validation failed: leaf list contains a cycle (list count exceeded actual leaf count)");
                return false;
            }

            previous = current;
            current = current.next;
        }

        // 链表长度必须等于实际叶子数量
        if (listLeafCount != actualLeafCount)
        {
            logger.info("Validation failed: leaf list length (" + listLeafCount + ") != actual leaf count (" + actualLeafCount + ")");
            return false;
        }

        return true;
    }

    /**
     * 递归收集所有叶子的深度。
     */
    private void collectLeafDepths(Node<K> node, int depth, List<Integer> depths)
    {
        if (node == null)
        {
            return;
        }
        if (node.isLeaf())
        {
            depths.add(depth);
        }
        else
        {
            InternalNode<K> internal = (InternalNode<K>) node;
            for (Node<K> child : internal.children)
            {
                collectLeafDepths(child, depth + 1, depths);
            }
        }
    }

    /**
     * 校验 firstLeaf 确实是树中最左侧的叶子。
     */
    private boolean validateFirstLeaf()
    {
        Node<K> node = root;
        while (!node.isLeaf())
        {
            InternalNode<K> internal = (InternalNode<K>) node;
            if (internal.children.isEmpty())
            {
                logger.info("Validation failed: internal node has no children while navigating to first leaf");
                return false;
            }
            node = internal.children.getFirst();
        }
        if (node != firstLeaf)
        {
            logger.info("Validation failed: firstLeaf does not match the leftmost leaf in the tree");
            return false;
        }
        return true;
    }

//    public boolean validate()
//    {
//        logger.info("Validating ...");
//        if (validate(root))
//        {
//            if (validateLeafs())
//            {
//                logger.info("Validation passed");
//                return true;
//            }
//            else
//            {
//                return false;
//            }
//        }
//        else
//        {
//            return false;
//        }
//    }
//
//    private boolean validate(Node<K> node)
//    {
//        if (node == null)
//        {
//            logger.info("Validation failed: null pointer found");
//            return false;
//        }
//        else
//        {
//            if (node.isLeaf())
//            {
////                logger.info("node " + node.keys + " is leaf");
//                LeafNode<K, V> leaf = (LeafNode<K, V>) node;
//                if (leaf.keys.size() != leaf.values.size())
//                {
//                    logger.info("Validation failed: leaf.keys.size() != leaf.values.size()");
//                    return false;
//                }
//                else
//                {
//                    if (leaf.keys.size() >= degree)
//                    {
//                        logger.info("Validation failed: leaf.keys.size() >= degree");
//                        return false;
//                    }
//                    else if (leaf != root && leaf.keys.size() < Math.ceil((double) degree / 2) - 1)
//                    {
//                        logger.info("Validation failed: leaf.keys.size() < Math.ceil((double) degree / 2) - 1");
//                        return false;
//                    }
//                    else
//                    {
//                        return validateKeysOrder(leaf);
//                    }
//                }
//            }
//            else
//            {

    /// /                logger.info("node " + node.keys + " is internal");
//                InternalNode<K> internal = (InternalNode<K>) node;
//                if (internal.keys.size() + 1 != internal.children.size())
//                {
//                    logger.info("Validation failed: internal.keys.size() + 1 != internal.children.size()");
//                    return false;
//                }
//                else
//                {
//                    if (internal.keys.size() >= degree)
//                    {
//                        logger.info("Validation failed: internal.keys.size() >= degree");
//                        return false;
//                    }
//                    else if (internal != root && (internal.keys.size() < Math.ceil((double) degree / 2) - 1))
//                    {
//                        logger.info("Validation failed: internal.keys.size() < Math.ceil((double) degree / 2) - 1");
//                        logger.info("Detail: " + internal.keys);
//                        return false;
//                    }
//                    else
//                    {
//                        if (validateKeysOrder(internal))
//                        {
//                            return validateChildren(internal);
//                        }
//                        else
//                        {
//                            return false;
//                        }
//                    }
//                }
//            }
//        }
//    }
//
//    private boolean validateChildren(InternalNode<K> internal)
//    {
//        for (int i = 0; i < internal.children.size(); i ++)
//        {
//            Node<K> child = internal.children.get(i);
//            if (i == internal.children.size() - 1)
//            {
//                if (child.getMinKey().compareTo(internal.keys.get(i - 1)) < 0)
//                {
//                    logger.info("Validation failed: child.getMinKey().compareTo(internal.keys.get(i - 1)) < 0");
//                    return false;
//                }
//                else
//                {
//                    if (!validate(child))
//                    {
//                        return validate(child);
//                    }
//                    else
//                    {
//                        // continue
//                    }
//                }
//            }
//            else
//            {
//                if (child.getMinKey().compareTo(internal.keys.get(i)) >= 0)
//                {
//                    logger.info("Validation failed: child.getMinKey().compareTo(internal.keys.get(i)) >= 0");
//                    return false;
//                }
//                else
//                {
//                    if (!validate(child))
//                    {
//                        return false;
//                    }
//                    else
//                    {
//                        // continue
//                    }
//                }
//            }
//        }
//        return true;
//    }
//
//    private boolean validateKeysOrder(Node<K> node)
//    {
//        for (int i = 0; i < node.keys.size() - 1; i ++)
//        {
//            if (node != root && node.keys.get(i).compareTo(node.keys.get(i + 1)) >= 0)
//            {
//                logger.info("Validation failed: node.keys.get(i).compareTo(node.keys.get(i + 1)) >= 0");
//                return false;
//            }
//        }
//        return true;
//    }
//
//
//    private boolean validateLeafs()
//    {
//        LeafNode<K, V> leaf = firstLeaf;
//        List<K> keys = null;
//        while (leaf != null)
//        {
//            if (keys != null)
//            {
//                K leftKey = keys.get(keys.size() - 1);
//                K rightKey = leaf.keys.get(leaf.keys.size() - 1);
//                if (leftKey.compareTo(rightKey) >= 0)
//                {
//                    return false;
//                }
//            }
//            keys = leaf.keys;
//            leaf = leaf.next;
//        }
//        return true;
//    }


    // Visualization ===================================================================================================

    public void printTree()
    {
        logger.info("Tree Structure: ");
        Queue<Node<K>> queue = new LinkedList<>();
        queue.add(root);

        while (!queue.isEmpty())
        {
            int levelSize = queue.size();
            for (int i = 0; i < levelSize; i++)
            {
                Node<K> node = queue.poll();
                assert node != null;
                logger.infoInline(node.keys + " ");

                if (!node.isLeaf())
                {
                    InternalNode<K> internal = (InternalNode<K>) node;
                    queue.addAll(internal.children);
                }
            }
            logger.infoBreakLine();
        }
    }

    void printLeafs()
    {
        logger.info("Leafs: ");
        LeafNode<K, V> node = firstLeaf;
        logger.info(node.keys.toString());
        while (node.hasNext())
        {
            node = node.next;
            logger.info(node.keys.toString());
        }
    }

    void printLeafValues()
    {
        logger.info("Values: ");
        LeafNode<K, V> leaf = firstLeaf;
        logger.info(leaf.values.toString());
        while (leaf.hasNext())
        {
            leaf = leaf.next;
            logger.info(leaf.values.toString());
        }
    }

    void printKeys(Node<K> node)
    {
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("[");
        StringJoiner stringJoiner = new StringJoiner(", ");
        for (K key : node.keys)
        {
            stringJoiner.add(key.toString());
        }
        stringBuilder.append(stringJoiner);
        stringBuilder.append("]");
        logger.info(stringBuilder.toString());
    }
}
