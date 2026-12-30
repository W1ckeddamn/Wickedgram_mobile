package com.exteragram.messenger.vault;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure Java policy evaluator for Anti-Delete, Media Vault scopes, presets, overrides, and TTL/quota rotation. */
public final class VaultPolicy {

    public static final int PRESET_SMART = 0;
    public static final int PRESET_DMS_ONLY = 1;
    public static final int PRESET_ALL = 2;
    public static final int PRESET_STORAGE_SAVER = 3;
    public static final int PRESET_CUSTOM = 4;

    /** No size limit was chosen yet; the archive is treated as unlimited until it is. */
    public static final int LIMIT_UNDECIDED = -1;
    public static final int DEFAULT_MAX_SIZE_GB = 2;

    public static final int MODE_DEFAULT = 0;
    public static final int MODE_ALWAYS = 1;
    public static final int MODE_NEVER = 2;

    public static final int ARCHIVER_NEW_ONLY = 0;
    public static final int ARCHIVER_FULL_SYNC = 1;

    public static final int MARK_TRASH = 0;
    public static final int MARK_CROSS = 1;
    public static final int MARK_EYE = 2;

    public static final int MARK_COLOR_THEME = 0;
    public static final int MARK_COLOR_RED = 1;

    public enum ChatKind {
        DM, GROUP, CHANNEL, BOT
    }

    public enum MediaKind {
        NONE, PHOTO, VIDEO, VOICE_ROUND, DOCUMENT, STICKER
    }

    public static final class PolicyConfig {
        public boolean antiDeleteEnabled = true;
        public boolean saveEditHistory = true;
        public boolean saveForBots = false;
        public boolean scopeDms = true;
        public boolean scopeGroups = true;
        public boolean scopeChannels = false;
        public boolean scopeArchived = false;
        public boolean archiveChannelComments = false;
        public boolean savePhotos = true;
        public boolean saveVideos = true;
        public boolean saveVoiceRounds = true;
        public boolean saveFiles = false;
        public boolean autoDownloadVault = true;
        public boolean onlyWifi = false;
        public int maxSizeMb = 50;
        public int ttlDays = 0;
        public int maxSizeGb = 0;
        public boolean backgroundArchiverEnabled = false;
        public int backgroundArchiverMode = ARCHIVER_NEW_ONLY;
    }

    public static final class ChatOverride {
        public int mode = MODE_DEFAULT;
        public boolean allowPhoto = true;
        public boolean allowVideo = true;
        public boolean allowVoiceRound = true;
        public boolean allowDocument = true;
        public int maxSizeMb = 0; // 0 = inherit global, -1 = unlimited
        public boolean neverExpire = false;

        public boolean hasCustomizations() {
            return mode != MODE_DEFAULT || !allowPhoto || !allowVideo || !allowVoiceRound || !allowDocument || maxSizeMb != 0 || neverExpire;
        }
    }

    public static final class VaultFileMeta {
        public final String name;
        public final long sizeBytes;
        public final long modifiedMs;
        public final boolean neverExpire;

        public VaultFileMeta(String name, long sizeBytes, long modifiedMs, boolean neverExpire) {
            this.name = name != null ? name : "";
            this.sizeBytes = Math.max(0L, sizeBytes);
            this.modifiedMs = modifiedMs;
            this.neverExpire = neverExpire;
        }
    }

    private VaultPolicy() {
    }

    public static PolicyConfig configForPreset(int preset) {
        PolicyConfig c = new PolicyConfig();
        switch (preset) {
            case PRESET_DMS_ONLY:
                c.scopeDms = true;
                c.scopeGroups = false;
                c.scopeChannels = false;
                c.saveForBots = false;
                c.savePhotos = true;
                c.saveVideos = true;
                c.saveVoiceRounds = true;
                c.saveFiles = true;
                c.maxSizeMb = 100;
                break;
            case PRESET_ALL:
                c.scopeDms = true;
                c.scopeGroups = true;
                c.scopeChannels = true;
                c.saveForBots = true;
                c.scopeArchived = true;
                c.archiveChannelComments = true;
                c.savePhotos = true;
                c.saveVideos = true;
                c.saveVoiceRounds = true;
                c.saveFiles = true;
                c.maxSizeMb = 0;
                break;
            case PRESET_STORAGE_SAVER:
                c.scopeDms = true;
                c.scopeGroups = false;
                c.scopeChannels = false;
                c.saveForBots = false;
                c.savePhotos = true;
                c.saveVideos = false;
                c.saveVoiceRounds = true;
                c.saveFiles = false;
                c.maxSizeMb = 5;
                break;
            case PRESET_SMART:
            default:
                c.scopeDms = true;
                c.scopeGroups = true;
                c.scopeChannels = false;
                c.saveForBots = false;
                c.savePhotos = true;
                c.saveVideos = true;
                c.saveVoiceRounds = true;
                c.saveFiles = false;
                c.maxSizeMb = 50;
                break;
        }
        return c;
    }

    public static boolean isAntiDeleteActive(
            PolicyConfig cfg,
            ChatOverride override,
            ChatKind kind,
            boolean isArchived,
            boolean isChannelComment) {
        if (cfg == null) {
            return false;
        }
        int mode = override != null ? override.mode : MODE_DEFAULT;
        if (mode == MODE_NEVER) {
            return false;
        }
        if (mode == MODE_ALWAYS) {
            return true;
        }
        if (!cfg.antiDeleteEnabled) {
            return false;
        }
        if (kind == ChatKind.BOT && !cfg.saveForBots) {
            return false;
        }
        if (isArchived && !cfg.scopeArchived) {
            return false;
        }
        if (isChannelComment && cfg.archiveChannelComments) {
            return true;
        }
        return switch (kind) {
            case DM, BOT -> cfg.scopeDms;
            case GROUP -> cfg.scopeGroups;
            case CHANNEL -> cfg.scopeChannels;
        };
    }

    public static boolean canVaultMedia(
            PolicyConfig cfg,
            ChatOverride override,
            ChatKind kind,
            MediaKind media,
            long fileSizeBytes,
            boolean isArchived,
            boolean isChannelComment,
            boolean isWifi) {
        if (cfg == null || media == null || media == MediaKind.NONE || media == MediaKind.STICKER) {
            return false;
        }
        if (cfg.onlyWifi && !isWifi) {
            return false;
        }
        int mode = override != null ? override.mode : MODE_DEFAULT;
        if (mode == MODE_NEVER) {
            return false;
        }
        if (mode == MODE_DEFAULT) {
            if (!cfg.autoDownloadVault && !cfg.backgroundArchiverEnabled) {
                return false;
            }
            if (kind == ChatKind.BOT && !cfg.saveForBots) {
                return false;
            }
            if (isArchived && !cfg.scopeArchived) {
                return false;
            }
            boolean inChatScope = switch (kind) {
                case DM, BOT -> cfg.scopeDms;
                case GROUP -> cfg.scopeGroups || (isChannelComment && cfg.archiveChannelComments);
                case CHANNEL -> cfg.scopeChannels || (isChannelComment && cfg.archiveChannelComments);
            };
            if (!inChatScope) {
                return false;
            }
            boolean globalTypeAllowed = switch (media) {
                case PHOTO -> cfg.savePhotos;
                case VIDEO -> cfg.saveVideos;
                case VOICE_ROUND -> cfg.saveVoiceRounds;
                case DOCUMENT -> cfg.saveFiles;
                default -> false;
            };
            if (!globalTypeAllowed) {
                return false;
            }
        }
        if (override != null) {
            boolean chatTypeAllowed = switch (media) {
                case PHOTO -> override.allowPhoto;
                case VIDEO -> override.allowVideo;
                case VOICE_ROUND -> override.allowVoiceRound;
                case DOCUMENT -> override.allowDocument;
                default -> false;
            };
            if (!chatTypeAllowed) {
                return false;
            }
        }
        int effectiveMaxMb = (override != null && override.maxSizeMb != 0) ? override.maxSizeMb : cfg.maxSizeMb;
        if (effectiveMaxMb > 0 && fileSizeBytes > (long) effectiveMaxMb * 1024L * 1024L) {
            return false;
        }
        return true;
    }

    /** A new installation starts with the default limit; an existing archive keeps growing until the user answers. */
    public static int initialMaxSizeGb(int current, boolean archiveEmpty) {
        return current == LIMIT_UNDECIDED && archiveEmpty ? DEFAULT_MAX_SIZE_GB : current;
    }

    public static boolean shouldEvictByTtl(long fileMtimeMs, long nowMs, int ttlDays, boolean neverExpire) {
        if (neverExpire || ttlDays <= 0 || fileMtimeMs <= 0L) {
            return false;
        }
        long maxAgeMs = (long) ttlDays * 24L * 3600L * 1000L;
        return nowMs - fileMtimeMs > maxAgeMs;
    }

    public static List<VaultFileMeta> computeRotationDeletions(
            List<VaultFileMeta> files,
            long nowMs,
            int ttlDays,
            int maxSizeGb) {
        if (files == null || files.isEmpty()) {
            return Collections.emptyList();
        }
        ArrayList<VaultFileMeta> toDelete = new ArrayList<>();
        ArrayList<VaultFileMeta> surviving = new ArrayList<>();

        long survivingBytes = 0L;
        for (VaultFileMeta meta : files) {
            if (meta == null) {
                continue;
            }
            if (meta.sizeBytes == 0L || shouldEvictByTtl(meta.modifiedMs, nowMs, ttlDays, meta.neverExpire)) {
                toDelete.add(meta);
            } else {
                surviving.add(meta);
                survivingBytes += meta.sizeBytes;
            }
        }

        if (maxSizeGb > 0) {
            long maxQuotaBytes = (long) maxSizeGb * 1024L * 1024L * 1024L;
            if (survivingBytes > maxQuotaBytes) {
                surviving.sort((a, b) -> Long.compare(a.modifiedMs, b.modifiedMs));
                for (VaultFileMeta meta : surviving) {
                    if (survivingBytes <= maxQuotaBytes) {
                        break;
                    }
                    if (meta.neverExpire) {
                        continue;
                    }
                    toDelete.add(meta);
                    survivingBytes -= meta.sizeBytes;
                }
            }
        }
        return toDelete;
    }
}
