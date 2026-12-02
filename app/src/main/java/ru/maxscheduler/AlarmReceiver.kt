package ru.maxscheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val p=context.getSharedPreferences("prefs",Context.MODE_PRIVATE)
        val chat=p.getString("chat","") ?: ""
        val message=p.getString("message","") ?: ""
        if(chat.isNotBlank() && message.isNotBlank()) {
            p.edit().putString("pending_chat",chat).putString("pending_message",message).putLong("pending_at",System.currentTimeMillis()).apply()
            val launch=context.packageManager.getLaunchIntentForPackage("ru.oneme.app")
                ?: context.packageManager.getLaunchIntentForPackage("ru.oneme")
            if(launch!=null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                context.startActivity(launch)
            } else Toast.makeText(context,"MAX не найден. Установи MAX и проверь пакет приложения.",Toast.LENGTH_LONG).show()
        }
        Scheduler.schedule(context)
    }
}
