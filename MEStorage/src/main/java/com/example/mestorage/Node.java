package com.example.mestorage;

/** One block that belongs to an ME network. Plain nodes are cables and terminals. */
public class Node {
    public final NodeKey key;
    public final NodeType type;

    public Node(NodeKey key, NodeType type) {
        this.key = key;
        this.type = type;
    }
}
