package com.rgplayer.shared.db

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

class DesktopSqlDatabase(override val dbPath: String) : SqlDatabase {
    private val connection: Connection

    init {
        File(dbPath).parentFile?.mkdirs()
        connection = DriverManager.getConnection("jdbc:sqlite:$dbPath")
        connection.createStatement().use { stmt ->
            stmt.execute("PRAGMA journal_mode=WAL;")
            stmt.execute("PRAGMA foreign_keys=ON;")
            stmt.execute("PRAGMA busy_timeout=5000;")
        }
    }

    @Synchronized
    override fun execute(sql: String, args: List<Any?>) {
        if (args.isEmpty()) {
            connection.createStatement().use { it.execute(sql) }
        } else {
            connection.prepareStatement(sql).use { ps ->
                args.forEachIndexed { index, value -> ps.setObject(index + 1, value) }
                ps.executeUpdate()
            }
        }
    }

    @Synchronized
    override fun <T> query(sql: String, args: List<Any?>, mapper: (SqlRow) -> T): List<T> {
        val results = mutableListOf<T>()
        connection.prepareStatement(sql).use { ps ->
            args.forEachIndexed { index, value -> ps.setObject(index + 1, value) }
            ps.executeQuery().use { rs ->
                val row = JdbcSqlRow(rs)
                while (rs.next()) {
                    results += mapper(row)
                }
            }
        }
        return results
    }

    @Synchronized
    override fun <T> transaction(block: () -> T): T {
        val prevAutoCommit = connection.autoCommit
        connection.autoCommit = false
        return try {
            val result = block()
            connection.commit()
            result
        } catch (t: Throwable) {
            runCatching { connection.rollback() }
            throw t
        } finally {
            connection.autoCommit = prevAutoCommit
        }
    }

    @Synchronized
    override fun checkpoint() {
        runCatching {
            connection.createStatement().use { it.execute("PRAGMA wal_checkpoint(FULL);") }
        }
    }

    @Synchronized
    override fun close() {
        checkpoint()
        connection.close()
    }
}

private class JdbcSqlRow(private val rs: ResultSet) : SqlRow {
    override fun getString(column: String): String? = rs.getString(column)

    override fun getLong(column: String): Long? {
        val v = rs.getLong(column)
        return if (rs.wasNull()) null else v
    }

    override fun getInt(column: String): Int? {
        val v = rs.getInt(column)
        return if (rs.wasNull()) null else v
    }

    override fun getDouble(column: String): Double? {
        val v = rs.getDouble(column)
        return if (rs.wasNull()) null else v
    }
}
