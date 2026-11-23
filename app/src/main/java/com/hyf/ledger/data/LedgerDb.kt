package com.hyf.ledger.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.hyf.ledger.LedgerApp

/**
 * 直接用 SQLiteOpenHelper 执行 assets/schema.sql。
 *
 * 为什么不用 Room：schema.sql 是唯一真源，Room 的 @Entity 会形成第二份 schema，
 * 一旦列名/类型对不上，编译期不报错、运行期才崩。等表结构稳定后再迁 Room。
 */
class LedgerDb private constructor(context: Context) : SQLiteOpenHelper(
    context.applicationContext, DB_NAME, null, DB_VERSION
) {

    private val appContext = context.applicationContext

    init {
        // WAL：采集线程写、UI 线程读，不互相阻塞
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        val script = appContext.assets.open(SCHEMA_ASSET).bufferedReader().use { it.readText() }
        runScript(db, script)
        Log.i(LedgerApp.TAG, "schema applied from assets, db=$DB_NAME")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 增量迁移：保留已有账目和用户自建分类
        Log.i(LedgerApp.TAG, "db upgrade $oldVersion -> $newVersion")
        if (oldVersion < 3) {
            // v2 的库是在收入分类写进 schema.sql 之前建的，
            // schema 只在 onCreate 跑，所以这里必须补一次。
            seedIncomeTree(db)
        }
    }

    /** 幂等：缺口才插，已有的不覆盖 */
    private fun seedIncomeTree(db: SQLiteDatabase) {
        runCatching {
            db.execSQL(
                "INSERT OR IGNORE INTO category " +
                    "(id,name,parent_id,level,sort,exclude_from_stats) VALUES " +
                    "('income','收入',NULL,1,140,0)"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO category (id,name,parent_id,level,sort,exclude_from_stats) VALUES " +
                    "('income.salary','工资','income',2,1,0)," +
                    "('income.redpacket','红包','income',2,2,0)," +
                    "('income.bonus','奖金','income',2,3,0)," +
                    "('income.reimbursement','报销','income',2,4,0)," +
                    "('income.investment','投资理财','income',2,5,0)," +
                    "('income.other','其他收入','income',2,6,0)"
            )
            Log.i(LedgerApp.TAG, "income category tree seeded")
        }.onFailure {
            Log.e(LedgerApp.TAG, "seed income tree failed", it)
        }
    }

    private fun runScript(db: SQLiteDatabase, raw: String) {
        val cleaned = raw.lineSequence()
            .filterNot { it.trimStart().startsWith("--") }
            .joinToString("\n")

        var ok = 0
        var failed = 0
        cleaned.split(';').forEach { chunk ->
            val stmt = chunk.trim()
            if (stmt.isEmpty()) return@forEach
            if (stmt.uppercase().startsWith("PRAGMA")) return@forEach
            try {
                db.execSQL(stmt)
                ok++
            } catch (e: Exception) {
                failed++
                Log.e(LedgerApp.TAG, "sql failed: ${stmt.take(80)}", e)
            }
        }
        Log.i(LedgerApp.TAG, "schema executed, ok=$ok failed=$failed")
    }

    companion object {
        private const val DB_NAME = "ledger.db"
        private const val DB_VERSION = 3
        private const val SCHEMA_ASSET = "schema.sql"

        @Volatile
        private var instance: LedgerDb? = null

        fun get(context: Context): LedgerDb =
            instance ?: synchronized(this) {
                instance ?: LedgerDb(context).also { instance = it }
            }
    }
}
