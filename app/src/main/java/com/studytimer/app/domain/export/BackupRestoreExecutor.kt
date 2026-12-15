// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.domain.export

import com.studytimer.app.i18n.localized
import com.studytimer.app.i18n.userMessageOrNull

/**
 * Explicit outcome for multi-store portable backup restore.
 * Never conflates a pre-commit failure (where existing data is guaranteed untouched) with a
 * partial commit failure where compensating rollback also failed.
 */
sealed interface BackupRestoreOutcome {
    data object Success : BackupRestoreOutcome
    data class FailedPreserved(val message: String) : BackupRestoreOutcome
    data class PartialFailureRetryable(val message: String) : BackupRestoreOutcome
}

interface BackupRestoreSteps {
    /** Snapshots current Room rows & creates a temporary backup of any existing clock photo. */
    suspend fun snapshotCurrentState()

    /** Stages and validates embedded photo/audio media and pre-creates the new custom channel. */
    suspend fun stageAndVerifyMedia()

    /** Atomically replaces Room tables (subjects, sessions, drafts, reset active timer). */
    suspend fun commitRoom()

    /** Swaps the staged clock photo into place (prior photo backup remains intact until DataStore commits). */
    suspend fun swapStagedPhoto()

    /** Atomically commits restored DataStore goals and preferences. */
    suspend fun commitDataStore()

    /** Compensating rollback: restores snapshotted Room rows and previous clock photo if DataStore failed. */
    suspend fun compensateRoomAndPhoto()

    /** Removes ONLY newly staged, uncommitted assets (temp photo, staged sound, pre-created channel). */
    suspend fun cleanupNewlyStagedAssets()

    /** Removes the temporary backup copy of the previous clock photo. */
    suspend fun cleanupPreviousPhotoBackup()

    /** Post-commit best-effort cleanup of superseded previous sound/channel/photo backup + channel sync. */
    suspend fun cleanupObsoletePreviousAssetsAndSyncChannels()
}

/**
 * Coordinates the 3-phase multi-store backup restore with strict pre-commit vs post-commit isolation:
 * - Phase 1 (Pre-commit): snapshot + media/channel staging. Any error cleans ONLY newly staged
 *   assets and returns [BackupRestoreOutcome.FailedPreserved].
 * - Phase 2 (Commit): Room transaction -> photo swap -> DataStore commit. If Room fails, cleans
 *   staged assets and returns [BackupRestoreOutcome.FailedPreserved]. If DataStore fails after Room
 *   committed, runs compensating Room + photo rollback; returns [BackupRestoreOutcome.FailedPreserved]
 *   if rollback succeeds, or [BackupRestoreOutcome.PartialFailureRetryable] if rollback also fails.
 * - Phase 3 (Post-commit): Once BOTH Room and DataStore have committed, newly referenced sound,
 *   channel, and photo assets are NEVER deleted. Only superseded obsolete assets are cleaned up
 *   best-effort; cleanup errors do not convert a committed restore into a failure.
 */
object BackupRestoreExecutor {
    suspend fun execute(steps: BackupRestoreSteps): BackupRestoreOutcome {
        // Phase 1: Snapshot & pre-commit staging
        try {
            steps.snapshotCurrentState()
            steps.stageAndVerifyMedia()
        } catch (t: Throwable) {
            runCatching { steps.cleanupNewlyStagedAssets() }
            runCatching { steps.cleanupPreviousPhotoBackup() }
            return BackupRestoreOutcome.FailedPreserved(
                t.userMessageOrNull() ?: localized("Backup staging failed.", "备份暂存失败。")
            )
        }

        // Phase 2a: Room atomic transaction
        try {
            steps.commitRoom()
        } catch (t: Throwable) {
            runCatching { steps.cleanupNewlyStagedAssets() }
            runCatching { steps.cleanupPreviousPhotoBackup() }
            return BackupRestoreOutcome.FailedPreserved(
                t.userMessageOrNull() ?: localized("Database restore failed.", "数据库恢复失败。")
            )
        }

        // Phase 2b: Photo swap + DataStore atomic commit (with compensating rollback on failure)
        try {
            steps.swapStagedPhoto()
            steps.commitDataStore()
        } catch (commitError: Throwable) {
            // DataStore did NOT commit -> newly staged sound & channel are NOT referenced by preferences; clean them up.
            runCatching { steps.cleanupNewlyStagedAssets() }
            val compensated = runCatching { steps.compensateRoomAndPhoto() }.isSuccess
            runCatching { steps.cleanupPreviousPhotoBackup() }
            val reason = commitError.userMessageOrNull()
                ?: localized("Preferences commit failed.", "设置保存失败。")
            return if (compensated) {
                BackupRestoreOutcome.FailedPreserved(reason)
            } else {
                BackupRestoreOutcome.PartialFailureRetryable(
                    localized("Restore was interrupted after updating local database ($reason). Retry restoring the same backup file to finish cleanly without duplicates.", "更新本地数据库后恢复中断（${reason}）。请用同一份备份重试，不会产生重复记录。")
                )
            }
        }

        // Phase 3: Post-commit best-effort cleanup ONLY for superseded previous assets.
        // Room AND DataStore have both committed; NEVER delete newly referenced sound, channel, or photo.
        runCatching { steps.cleanupObsoletePreviousAssetsAndSyncChannels() }
        runCatching { steps.cleanupPreviousPhotoBackup() }
        return BackupRestoreOutcome.Success
    }
}
