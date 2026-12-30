package com.exteragram.messenger.vault;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Enforces TTL and GB quota limits on the isolated Vault without touching normal Telegram media cache. */
public final class VaultRotator {

    public interface RotationCallback {
        void onDone(long freedBytes, int deletedCount);
    }

    /** One flag per account: a shared flag skipped every account but the first at launch. */
    private static final AtomicBoolean[] running = new AtomicBoolean[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < running.length; i++) {
            running[i] = new AtomicBoolean(false);
        }
    }

    private VaultRotator() {
    }

    /** True when no account has files in Vault. */
    public static boolean isArchiveEmpty() {
        File[] owners = new File(ApplicationLoader.getFilesDirFixed(), "wg_vault").listFiles();
        if (owners == null) {
            return true;
        }
        for (File owner : owners) {
            String[] names = owner.list();
            if (names != null && names.length > 0) {
                return false;
            }
        }
        return true;
    }

    public static void runRotation(int account, RotationCallback callback) {
        final AtomicBoolean isRunning = running[account];
        if (!isRunning.compareAndSet(false, true)) {
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onDone(0L, 0));
            }
            return;
        }

        if (ExteraConfig.getVaultMaxSizeGb() == VaultPolicy.LIMIT_UNDECIDED) {
            int initial = VaultPolicy.initialMaxSizeGb(VaultPolicy.LIMIT_UNDECIDED, isArchiveEmpty());
            if (initial != VaultPolicy.LIMIT_UNDECIDED) {
                ExteraConfig.setVaultMaxSizeGb(initial);
            }
        }
        final int ttlDays = ExteraConfig.getVaultTtlDays();
        final int maxSizeGb = ExteraConfig.getVaultMaxSizeGb();
        if (ttlDays <= 0 && maxSizeGb <= 0) {
            isRunning.set(false);
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onDone(0L, 0));
            }
            return;
        }

        VaultManager vault = VaultManager.getInstance(account);
        VaultPreferences prefs = VaultPreferences.getInstance(account);

        vault.getVaultRecords(0L, records -> {
            Utilities.globalQueue.postRunnable(() -> {
                long freedBytes = 0L;
                int deletedCount = 0;
                try {
                    File vaultDir = vault.getVaultDir();
                    if (vaultDir != null && vaultDir.exists() && records != null) {
                        HashMap<String, Boolean> neverExpireByName = new HashMap<>();
                        for (VaultManager.VaultFileRecord rec : records) {
                            if (rec != null && !rec.fileName.isEmpty()) {
                                boolean prot = prefs.isChatNeverExpire(rec.dialogId);
                                if (prot) {
                                    neverExpireByName.put(rec.fileName, Boolean.TRUE);
                                }
                            }
                        }

                        File[] files = vaultDir.listFiles();
                        if (files != null && files.length > 0) {
                            ArrayList<VaultPolicy.VaultFileMeta> metas = new ArrayList<>(files.length);
                            HashMap<String, File> fileMap = new HashMap<>(files.length);
                            for (File f : files) {
                                if (f != null && f.isFile()) {
                                    boolean neverExpire = Boolean.TRUE.equals(neverExpireByName.get(f.getName()));
                                    metas.add(new VaultPolicy.VaultFileMeta(f.getName(), f.length(), f.lastModified(), neverExpire));
                                    fileMap.put(f.getName(), f);
                                }
                            }
                            List<VaultPolicy.VaultFileMeta> toDelete = VaultPolicy.computeRotationDeletions(
                                    metas, System.currentTimeMillis(), ttlDays, maxSizeGb);
                            for (VaultPolicy.VaultFileMeta meta : toDelete) {
                                File f = fileMap.get(meta.name);
                                if (f != null && f.exists()) {
                                    long len = f.length();
                                    if (f.delete()) {
                                        freedBytes += len;
                                        deletedCount++;
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                }

                final long totalFreed = freedBytes;
                final int totalDeleted = deletedCount;
                if (totalDeleted > 0) {
                    vault.pruneOrphanDatabaseEntries(ignored -> {
                        isRunning.set(false);
                        if (callback != null) {
                            AndroidUtilities.runOnUIThread(() -> callback.onDone(totalFreed, totalDeleted));
                        }
                    });
                } else {
                    isRunning.set(false);
                    if (callback != null) {
                        AndroidUtilities.runOnUIThread(() -> callback.onDone(totalFreed, totalDeleted));
                    }
                }
            });
        });
    }
}
