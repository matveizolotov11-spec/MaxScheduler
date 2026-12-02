package ru.maxscheduler

import android.app.*
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Calendar

class MainActivity : Activity() {
    private lateinit var chat: EditText
    private lateinit var message: EditText
    private lateinit var time: TimePicker
    private lateinit var day: Spinner
    private val days = listOf("Каждый день","Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = getSharedPreferences("prefs", MODE_PRIVATE)
        val layout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(36,32,36,24); setBackgroundColor(0xFF10131B.toInt()) }
        fun label(s:String) = TextView(this).apply { text=s; textSize=15f; setTextColor(0xFFB9C2D0.toInt()); setPadding(0,18,0,8) }
        fun edit(hintText:String, value:String="") = EditText(this).apply {
            hint=hintText; setText(value); textSize=16f; setTextColor(-1); setHintTextColor(0xFF788397.toInt())
            setBackgroundColor(0xFF202634.toInt()); setPadding(18,12,18,12)
        }
        layout.addView(TextView(this).apply { text="MAX • РАСПИСАНИЕ"; textSize=24f; setTextColor(-1); setPadding(0,0,0,8) })
        layout.addView(TextView(this).apply { text="Личная автоматизация отправки"; textSize=14f; setTextColor(0xFF8D9AAF.toInt()) })
        layout.addView(label("Название чата (точно как в MAX)"))
        chat=edit("Например: Наш класс",p.getString("chat","") ?: ""); layout.addView(chat)
        layout.addView(label("Текст сообщения"))
        message=edit("Например: Занимаю 2 ряд, 3 парту",p.getString("message","") ?: ""); layout.addView(message)
        layout.addView(label("День отправки"))
        day=Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, days); setSelection(p.getInt("day",0)) }
        layout.addView(day)
        layout.addView(label("Время"))
        time=TimePicker(this).apply { setIs24HourView(true); hour=p.getInt("hour",7); minute=p.getInt("minute",30) }
        layout.addView(time)
        val save=Button(this).apply { text="СОХРАНИТЬ РАСПИСАНИЕ"; setOnClickListener { saveSchedule() } }
        layout.addView(save)
        val access=Button(this).apply { text="ВКЛЮЧИТЬ ДОСТУП К АВТОМАТИЗАЦИИ"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        layout.addView(access)
        val alarm=Button(this).apply { text="РАЗРЕШИТЬ ТОЧНЫЕ БУДИЛЬНИКИ"; setOnClickListener {
            if (android.os.Build.VERSION.SDK_INT >= 31) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        } }
        layout.addView(alarm)
        layout.addView(TextView(this).apply {
            text="Важно: Android может ограничивать фоновые запуски. MAX должен быть установлен и авторизован. Сервис управляет экраном MAX через системную службу специальных возможностей; интерфейс MAX может измениться, поэтому успешная отправка не гарантируется. Не отправляйте сообщения без согласия участников чата."
            textSize=12f; setTextColor(0xFFFFC66D.toInt()); setPadding(0,20,0,0)
        })
        val scroll=ScrollView(this).apply { addView(layout) }; setContentView(scroll)
    }

    private fun saveSchedule() {
        val c=chat.text.toString().trim(); val m=message.text.toString().trim()
        if(c.isEmpty() || m.isEmpty()) { Toast.makeText(this,"Заполни чат и сообщение",Toast.LENGTH_LONG).show(); return }
        val d=day.selectedItemPosition
        val h=time.hour; val min=time.minute
        getSharedPreferences("prefs",MODE_PRIVATE).edit().putString("chat",c).putString("message",m)
            .putInt("day",d).putInt("hour",h).putInt("minute",min).putBoolean("enabled",true).apply()
        Scheduler.schedule(this)
        Toast.makeText(this,"Расписание сохранено",Toast.LENGTH_LONG).show()
    }
}

object Scheduler {
    fun schedule(ctx: Context) {
        val p=ctx.getSharedPreferences("prefs",Context.MODE_PRIVATE)
        if(!p.getBoolean("enabled",false)) return
        val day=p.getInt("day",0); val hour=p.getInt("hour",7); val minute=p.getInt("minute",30)
        val now=Calendar.getInstance()
        val next=Calendar.getInstance().apply {
            set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0); set(Calendar.HOUR_OF_DAY,hour); set(Calendar.MINUTE,minute)
            if(day==0) { if(timeInMillis<=now.timeInMillis) add(Calendar.DAY_OF_YEAR,1) }
            else {
                val target=when(day){1->Calendar.MONDAY;2->Calendar.TUESDAY;3->Calendar.WEDNESDAY;4->Calendar.THURSDAY;5->Calendar.FRIDAY;6->Calendar.SATURDAY;else->Calendar.SUNDAY}
                while(get(Calendar.DAY_OF_WEEK)!=target || timeInMillis<=now.timeInMillis) add(Calendar.DAY_OF_YEAR,1)
            }
        }
        val pi=PendingIntent.getBroadcast(ctx,101,Intent(ctx,AlarmReceiver::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am=ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if(android.os.Build.VERSION.SDK_INT>=31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.timeInMillis,pi)
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.timeInMillis,pi)
    }
}
