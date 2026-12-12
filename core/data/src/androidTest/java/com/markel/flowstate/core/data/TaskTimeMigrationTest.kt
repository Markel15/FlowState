package com.markel.flowstate.core.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.markel.flowstate.core.data.local.FlowStateDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the migration SQL on a real SQLite database; Room schema validation is separate. */
@RunWith(AndroidJUnit4::class)
class TaskTimeMigrationTest {
    @Test
    fun migration21to22_preservesExistingTaskAndAddsNullTime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "task-time-migration-test.db"
        context.deleteDatabase(name)
        fun helper(version: Int) = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(
                object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY, title TEXT NOT NULL, dueDate INTEGER)")
                        db.execSQL("INSERT INTO tasks (id, title, dueDate) VALUES (1, 'Existing', 12345)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        FlowStateDatabase.MIGRATION_21_22.migrate(db)
                    }
                }
            ).build()
        )
        try {
            helper(21).use { it.writableDatabase }
            helper(22).use { upgraded ->
                upgraded.readableDatabase.query("SELECT id, title, dueDate, dueTimeMinutes FROM tasks").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                    assertEquals("Existing", cursor.getString(1))
                    assertEquals(12345L, cursor.getLong(2))
                    assertTrue(cursor.isNull(3))
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
