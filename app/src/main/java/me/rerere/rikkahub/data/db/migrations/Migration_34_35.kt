package me.rerere.rikkahub.data.db.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private const val TAG = "Migration_34_35"

/**
 * 上游 RikkaHub `34 -> 35`：会话表新增 `preview` 列（最后一条消息摘要），并给已有会话补上。
 *
 * 之后每次保存会话都会重新计算，补摘要只处理升级前就存在的会话。
 */
val Migration_34_35 = object : Migration(34, 35) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i(TAG, "migrate: start migrate from 34 to 35 (conversation preview)")
        db.execSQL("ALTER TABLE `ConversationEntity` ADD COLUMN `preview` TEXT NOT NULL DEFAULT ''")
        fillConversationPreviews(db)
        Log.i(TAG, "migrate: migrate from 34 to 35 success")
    }
}
