package com.transvima.controlviajesextra

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Trip(
    val id: Long,
    val fecha: String,
    val ruta: String,
    val placa: String,
    val monto: Double,
    val otorgado: String,
    val obs: String,
    val pagado: Boolean,
    val fechaPago: String?,
    val hora: String = "",
    val rech: Boolean = false
)

data class Jornada(val id: Long, val fecha: String, val ruta: String, val hora: String)

class Db(ctx: Context) : SQLiteOpenHelper(ctx, "controlviajes.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE trips (" +
                "id INTEGER PRIMARY KEY, fecha TEXT NOT NULL, ruta TEXT NOT NULL, placa TEXT NOT NULL, " +
                "monto REAL NOT NULL, otorgado TEXT NOT NULL DEFAULT '', obs TEXT NOT NULL DEFAULT '', " +
                "pagado INTEGER NOT NULL DEFAULT 0, fecha_pago TEXT)"
        )
        db.execSQL("CREATE TABLE settings (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        onUpgrade(db, 1, 2)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE trips ADD COLUMN hora TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE trips ADD COLUMN rech INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE TABLE jornada (id INTEGER PRIMARY KEY, fecha TEXT NOT NULL, ruta TEXT NOT NULL, hora TEXT NOT NULL)")
        }
    }

    fun jornadas(): List<Jornada> {
        val out = ArrayList<Jornada>()
        readableDatabase.rawQuery("SELECT id,fecha,ruta,hora FROM jornada ORDER BY fecha,hora,id", null).use { c ->
            while (c.moveToNext()) out.add(Jornada(c.getLong(0), c.getString(1), c.getString(2), c.getString(3)))
        }
        return out
    }

    fun trips(): List<Trip> {
        val out = ArrayList<Trip>()
        readableDatabase.rawQuery(
            "SELECT id,fecha,ruta,placa,monto,otorgado,obs,pagado,fecha_pago,hora,rech FROM trips ORDER BY fecha,id", null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Trip(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getDouble(4),
                        c.getString(5), c.getString(6), c.getInt(7) == 1,
                        if (c.isNull(8)) null else c.getString(8),
                        c.getString(9), c.getInt(10) == 1
                    )
                )
            }
        }
        return out
    }

    fun driver(): String? =
        readableDatabase.rawQuery("SELECT v FROM settings WHERE k='driver'", null).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    fun replaceAll(driver: String, list: List<Trip>, reg: List<Jornada>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("trips", null, null)
            for (t in list) {
                val v = ContentValues()
                v.put("id", t.id)
                v.put("fecha", t.fecha)
                v.put("ruta", t.ruta)
                v.put("placa", t.placa)
                v.put("monto", t.monto)
                v.put("otorgado", t.otorgado)
                v.put("obs", t.obs)
                v.put("pagado", if (t.pagado) 1 else 0)
                v.put("fecha_pago", t.fechaPago)
                v.put("hora", t.hora)
                v.put("rech", if (t.rech) 1 else 0)
                db.insertOrThrow("trips", null, v)
            }
            db.delete("jornada", null, null)
            for (r in reg) {
                val v = ContentValues()
                v.put("id", r.id)
                v.put("fecha", r.fecha)
                v.put("ruta", r.ruta)
                v.put("hora", r.hora)
                db.insertOrThrow("jornada", null, v)
            }
            val s = ContentValues()
            s.put("k", "driver")
            s.put("v", driver)
            db.insertWithOnConflict("settings", null, s, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
