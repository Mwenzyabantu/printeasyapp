package com.printeasy.desktop.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Offline-first SQLite database for Print Easy Desktop.
 * Stores all synced/local files, print orders, paired phones, and staff privilege profiles.
 */
class DesktopDatabase(
    val baseDir: File = File(System.getProperty("user.home"), ".printeasy"),
) {
    val storageDir: File = File(System.getProperty("user.home"), "PrintEasyFiles").apply { mkdirs() }
    private val dbFile: File = File(baseDir, "printeasy_desktop.db")
    private val json = Json { ignoreUnknownKeys = true }

    init {
        baseDir.mkdirs()
        openConnection().use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS files (
                        id TEXT PRIMARY KEY,
                        file_name TEXT NOT NULL,
                        stored_path TEXT NOT NULL,
                        mime_type TEXT NOT NULL,
                        file_size_bytes INTEGER NOT NULL,
                        total_pages INTEGER NOT NULL,
                        bw_pages INTEGER NOT NULL,
                        color_pages INTEGER NOT NULL,
                        source TEXT NOT NULL,
                        sender_name TEXT NOT NULL,
                        recipient_name TEXT NOT NULL,
                        pickup_code TEXT NOT NULL,
                        is_synced INTEGER NOT NULL,
                        synced_peer_name TEXT NOT NULL,
                        is_marked INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        received_at_millis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS orders (
                        id TEXT PRIMARY KEY,
                        pickup_code TEXT NOT NULL,
                        customer_name TEXT NOT NULL,
                        file_name TEXT NOT NULL,
                        file_path TEXT NOT NULL,
                        source TEXT NOT NULL,
                        status TEXT NOT NULL,
                        bw_pages INTEGER NOT NULL,
                        color_pages INTEGER NOT NULL,
                        copies INTEGER NOT NULL,
                        total_zmw REAL NOT NULL,
                        note TEXT NOT NULL,
                        updated_at_millis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS paired_devices (
                        device_id TEXT PRIMARY KEY,
                        device_name TEXT NOT NULL,
                        last_ip TEXT NOT NULL,
                        connection_mode TEXT NOT NULL,
                        last_seen_millis INTEGER NOT NULL,
                        files_received INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                st.executeUpdate(
                    """
                    CREATE TABLE IF NOT EXISTS staff_privileges (
                        staff_id TEXT PRIMARY KEY,
                        payload_json TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
    }

    private fun openConnection(): Connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")

    fun upsertFile(record: DesktopFileRecord) {
        openConnection().use { conn ->
            conn.prepareStatement(
                """
                INSERT INTO files (
                    id, file_name, stored_path, mime_type, file_size_bytes,
                    total_pages, bw_pages, color_pages, source, sender_name,
                    recipient_name, pickup_code, is_synced, synced_peer_name,
                    is_marked, notes, received_at_millis
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    file_name=excluded.file_name,
                    stored_path=excluded.stored_path,
                    mime_type=excluded.mime_type,
                    file_size_bytes=excluded.file_size_bytes,
                    total_pages=excluded.total_pages,
                    bw_pages=excluded.bw_pages,
                    color_pages=excluded.color_pages,
                    source=excluded.source,
                    sender_name=excluded.sender_name,
                    recipient_name=excluded.recipient_name,
                    pickup_code=excluded.pickup_code,
                    is_synced=excluded.is_synced,
                    synced_peer_name=excluded.synced_peer_name,
                    is_marked=excluded.is_marked,
                    notes=excluded.notes,
                    received_at_millis=excluded.received_at_millis
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, record.id)
                ps.setString(2, record.fileName)
                ps.setString(3, record.storedPath)
                ps.setString(4, record.mimeType)
                ps.setLong(5, record.fileSizeBytes)
                ps.setInt(6, record.totalPages)
                ps.setInt(7, record.bwPages)
                ps.setInt(8, record.colorPages)
                ps.setString(9, record.source)
                ps.setString(10, record.senderName)
                ps.setString(11, record.recipientName)
                ps.setString(12, record.pickupCode)
                ps.setInt(13, if (record.isSynced) 1 else 0)
                ps.setString(14, record.syncedPeerName)
                ps.setInt(15, if (record.isMarked) 1 else 0)
                ps.setString(16, record.notes)
                ps.setLong(17, record.receivedAtMillis)
                ps.executeUpdate()
            }
        }
    }

    fun listFiles(): List<DesktopFileRecord> = openConnection().use { conn ->
        val out = mutableListOf<DesktopFileRecord>()
        conn.prepareStatement("SELECT * FROM files ORDER BY received_at_millis DESC").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    out += DesktopFileRecord(
                        id = rs.getString("id"),
                        fileName = rs.getString("file_name"),
                        storedPath = rs.getString("stored_path"),
                        mimeType = rs.getString("mime_type"),
                        fileSizeBytes = rs.getLong("file_size_bytes"),
                        totalPages = rs.getInt("total_pages"),
                        bwPages = rs.getInt("bw_pages"),
                        colorPages = rs.getInt("color_pages"),
                        source = rs.getString("source"),
                        senderName = rs.getString("sender_name"),
                        recipientName = rs.getString("recipient_name"),
                        pickupCode = rs.getString("pickup_code"),
                        isSynced = rs.getInt("is_synced") == 1,
                        syncedPeerName = rs.getString("synced_peer_name"),
                        isMarked = rs.getInt("is_marked") == 1,
                        notes = rs.getString("notes"),
                        receivedAtMillis = rs.getLong("received_at_millis"),
                    )
                }
            }
        }
        out
    }

    fun toggleFileMarked(id: String, marked: Boolean) {
        openConnection().use { conn ->
            conn.prepareStatement("UPDATE files SET is_marked = ? WHERE id = ?").use { ps ->
                ps.setInt(1, if (marked) 1 else 0)
                ps.setString(2, id)
                ps.executeUpdate()
            }
        }
    }

    fun upsertOrder(order: DesktopOrderRecord) {
        openConnection().use { conn ->
            conn.prepareStatement(
                """
                INSERT INTO orders (
                    id, pickup_code, customer_name, file_name, file_path,
                    source, status, bw_pages, color_pages, copies,
                    total_zmw, note, updated_at_millis
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    status=excluded.status,
                    file_path=excluded.file_path,
                    bw_pages=excluded.bw_pages,
                    color_pages=excluded.color_pages,
                    copies=excluded.copies,
                    total_zmw=excluded.total_zmw,
                    note=excluded.note,
                    updated_at_millis=excluded.updated_at_millis
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, order.id)
                ps.setString(2, order.pickupCode)
                ps.setString(3, order.customerName)
                ps.setString(4, order.fileName)
                ps.setString(5, order.filePath)
                ps.setString(6, order.source)
                ps.setString(7, order.status)
                ps.setInt(8, order.bwPages)
                ps.setInt(9, order.colorPages)
                ps.setInt(10, order.copies)
                ps.setDouble(11, order.totalZmw)
                ps.setString(12, order.note)
                ps.setLong(13, order.updatedAtMillis)
                ps.executeUpdate()
            }
        }
    }

    fun listOrders(): List<DesktopOrderRecord> = openConnection().use { conn ->
        val out = mutableListOf<DesktopOrderRecord>()
        conn.prepareStatement("SELECT * FROM orders ORDER BY updated_at_millis DESC").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    out += DesktopOrderRecord(
                        id = rs.getString("id"),
                        pickupCode = rs.getString("pickup_code"),
                        customerName = rs.getString("customer_name"),
                        fileName = rs.getString("file_name"),
                        filePath = rs.getString("file_path"),
                        source = rs.getString("source"),
                        status = rs.getString("status"),
                        bwPages = rs.getInt("bw_pages"),
                        colorPages = rs.getInt("color_pages"),
                        copies = rs.getInt("copies"),
                        totalZmw = rs.getDouble("total_zmw"),
                        note = rs.getString("note"),
                        updatedAtMillis = rs.getLong("updated_at_millis"),
                    )
                }
            }
        }
        out
    }

    fun upsertPairedDevice(device: PairedDeviceRecord) {
        openConnection().use { conn ->
            conn.prepareStatement(
                """
                INSERT INTO paired_devices (device_id, device_name, last_ip, connection_mode, last_seen_millis, files_received)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT(device_id) DO UPDATE SET
                    device_name=excluded.device_name,
                    last_ip=excluded.last_ip,
                    connection_mode=excluded.connection_mode,
                    last_seen_millis=excluded.last_seen_millis,
                    files_received=excluded.files_received
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, device.deviceId)
                ps.setString(2, device.deviceName)
                ps.setString(3, device.lastIpAddress)
                ps.setString(4, device.connectionMode)
                ps.setLong(5, device.lastSeenAtMillis)
                ps.setInt(6, device.filesReceivedCount)
                ps.executeUpdate()
            }
        }
    }

    fun listPairedDevices(): List<PairedDeviceRecord> = openConnection().use { conn ->
        val out = mutableListOf<PairedDeviceRecord>()
        conn.prepareStatement("SELECT * FROM paired_devices ORDER BY last_seen_millis DESC").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    out += PairedDeviceRecord(
                        deviceId = rs.getString("device_id"),
                        deviceName = rs.getString("device_name"),
                        lastIpAddress = rs.getString("last_ip"),
                        connectionMode = rs.getString("connection_mode"),
                        lastSeenAtMillis = rs.getLong("last_seen_millis"),
                        filesReceivedCount = rs.getInt("files_received"),
                    )
                }
            }
        }
        out
    }

    fun saveStaffProfile(profile: StaffMemberPrivilegeProfile) {
        openConnection().use { conn ->
            conn.prepareStatement(
                """
                INSERT INTO staff_privileges (staff_id, payload_json) VALUES (?, ?)
                ON CONFLICT(staff_id) DO UPDATE SET payload_json=excluded.payload_json
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, profile.staffId)
                ps.setString(2, json.encodeToString(profile))
                ps.executeUpdate()
            }
        }
    }

    fun listStaffProfiles(): List<StaffMemberPrivilegeProfile> = openConnection().use { conn ->
        val out = mutableListOf<StaffMemberPrivilegeProfile>()
        conn.prepareStatement("SELECT payload_json FROM staff_privileges").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    runCatching { json.decodeFromString<StaffMemberPrivilegeProfile>(rs.getString("payload_json")) }
                        .getOrNull()?.let { out += it }
                }
            }
        }
        out
    }
}
