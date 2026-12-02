package com.moyeon.senseguard

import android.content.Context
import com.moyeon.senseguard.engine.AlertMode
import com.moyeon.senseguard.engine.GuardProfile
import com.moyeon.senseguard.engine.Person
import com.moyeon.senseguard.engine.Seat
import com.moyeon.senseguard.engine.SeatRule
import org.json.JSONArray
import org.json.JSONObject

/** 규칙 프로필을 기기 안 SharedPreferences 에만 저장한다(서버 없음). */
class ProfileStore(context: Context) : ProfileRepo {
    private val prefs = context.getSharedPreferences("sense_guard_profile", Context.MODE_PRIVATE)

    override fun load(): GuardProfile {
        val d = GuardProfile()
        val people = runCatching {
            val arr = JSONArray(prefs.getString("people", null)!!)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Person(
                    o.getString("id"), o.getString("name"),
                    SeatRule(true, o.getInt("maxHeatLevel"), o.getInt("stepDownFloor"), o.getInt("autoStepDownMinutes")),
                )
            }
        }.getOrDefault(d.people)
        val sitting = runCatching {
            val o = JSONObject(prefs.getString("sitting", null)!!)
            Seat.entries.filter { o.has(it.name) }.associateWith { o.getString(it.name) }
        }.getOrDefault(d.sitting)
        return GuardProfile(
            people = people,
            sitting = sitting,
            cabinTempMaxC = prefs.getFloat("cabinTempMaxC", d.cabinTempMaxC),
            alertMode = runCatching { AlertMode.valueOf(prefs.getString("alertMode", null)!!) }.getOrDefault(d.alertMode),
        )
    }

    override fun save(p: GuardProfile) {
        val people = JSONArray()
        for (person in p.people) {
            people.put(
                JSONObject().put("id", person.id).put("name", person.name)
                    .put("maxHeatLevel", person.rule.maxHeatLevel)
                    .put("stepDownFloor", person.rule.stepDownFloor)
                    .put("autoStepDownMinutes", person.rule.autoStepDownMinutes),
            )
        }
        val sitting = JSONObject()
        for ((seat, id) in p.sitting) sitting.put(seat.name, id)
        prefs.edit()
            .putString("people", people.toString())
            .putString("sitting", sitting.toString())
            .putFloat("cabinTempMaxC", p.cabinTempMaxC)
            .putString("alertMode", p.alertMode.name)
            .apply()
    }
}
