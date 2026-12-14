package com.farinapay.app

import android.app.*
import android.content.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.time.*

class Reminders : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) return schedule(context)
        val raw = context.getSharedPreferences("farina_pay_local", Context.MODE_PRIVATE).getString("entries", "[]")
        val list: List<Entry> = runCatching { Gson().fromJson<List<Entry>>(raw, object : TypeToken<List<Entry>>() {}.type) }.getOrNull() ?: return
        val limit = LocalDate.now().plusDays(3)
        val due = list.filter { e -> e.pending && parseDate(e.due)?.let { !it.isAfter(limit) } == true }
        if (due.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("contas", "Vencimentos", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(context, "contas").setSmallIcon(R.drawable.ic_logo)
            .setContentTitle("${due.size} conta(s) vencida(s) ou a vencer")
            .setContentText(due.joinToString { it.title }).setContentIntent(open).setAutoCancel(true).build())
    }
    companion object {
        fun schedule(context: Context) {
            var at = LocalDate.now().atTime(9, 0).atZone(ZoneId.systemDefault())
            if (at.isBefore(ZonedDateTime.now())) at = at.plusDays(1)
            val pi = PendingIntent.getBroadcast(context, 1, Intent(context, Reminders::class.java), PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java)
                .setInexactRepeating(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pi)
        }
    }
}
