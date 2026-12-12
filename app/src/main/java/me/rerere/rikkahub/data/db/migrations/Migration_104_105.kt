package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private const val TAG = "Migration_104_105"

/**
 * 本 fork 104 -> 105：会话表新增 `preview` 列（最后一条消息摘要），并给已有会话补上，
 * 对应上游的 `34 -> 35`（[Migration_34_35]）。
 */
val Migration_104_105 = object : Migration(104, 105) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 104 to 105 (conversation preview)")
        db.execSQL("ALTER TABLE `ConversationEntity` ADD COLUMN `preview` TEXT NOT NULL DEFAULT ''")
        fillConversationPreviews(db)
        Log.i(TAG, "migrate: migrate from 104 to 105 success")
    }
}
