package com.exteragram.messenger.export;

public class VaultExportScopeTest {
    public static void main(String[] args) {
        var all = new VaultExportScope(-45, 0, false, 53);
        assert all.accepts(0, 0, 7, 0);
        assert all.accepts(-45, 77, 9, 4);
        var mine = new VaultExportScope(-45, 0, true, 53);
        assert mine.accepts(-45, 53, 7, 4);
        assert !mine.accepts(-45, 0, 7, 4);
        assert !mine.accepts(-45, -53, 7, 4);
        assert !mine.accepts(-45, 54, 7, 4);
        assert !mine.accepts(-46, 53, 7, 4);
        assert !new VaultExportScope(-45, 0, true, 0).accepts(-45, 0, 7, 4);

        var topic = new VaultExportScope(-45, 777, false, 53);
        assert topic.accepts(-45, 77, 777, 0);
        assert topic.accepts(-45, 77, 780, 777);
        assert !topic.accepts(-45, 77, 780, 778);
        assert !topic.accepts(-45, 77, 780, 0);
        assert !topic.accepts(-46, 77, 777, 777);
        assert !topic.accepts(0, 77, 780, 777);
        assert !new VaultExportScope(-45, 1, false, 53).accepts(-45, 77, 780, 0);
        var both = new VaultExportScope(-45, 777, true, 53);
        assert both.accepts(-45, 53, 780, 777);
        assert !both.accepts(-45, 77, 780, 777);
        assert !both.accepts(-45, 53, 780, 778);
        System.out.println("Vault export scope passed");
    }
}
