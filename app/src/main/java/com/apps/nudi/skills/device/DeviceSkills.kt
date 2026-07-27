package com.apps.nudi.skills.device

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.core.app.NotificationCompat
import com.apps.nudi.agent.NudiSkill
import com.apps.nudi.agent.SkillExecutionContext
import com.apps.nudi.agent.SkillResult
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONObject

/**
 * Fires an intent from the overlay service. Starting activities from the background is allowed
 * while SYSTEM_ALERT_WINDOW is granted; if the start is still blocked, fall back to a
 * high-priority notification whose tap fires the same intent (full-screen intents are off-limits
 * to non-alarm/call apps on Android 14+).
 */
private fun launchIntent(context: Context, intent: Intent, successMessage: String, fallbackTitle: String): SkillResult {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        SkillResult(successMessage)
    } catch (error: ActivityNotFoundException) {
        SkillResult("No app on this device can handle that", success = false)
    } catch (error: Exception) {
        postLaunchNotification(context, intent, fallbackTitle)
        SkillResult("$fallbackTitle — tap the notification to continue")
    }
}

private fun postLaunchNotification(context: Context, intent: Intent, title: String) {
    val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
    notificationManager.createNotificationChannel(
        NotificationChannel(ACTIONS_CHANNEL_ID, "Nudi actions", NotificationManager.IMPORTANCE_HIGH),
    )
    val pending = PendingIntent.getActivity(
        context,
        ACTIONS_NOTIFICATION_ID,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    notificationManager.notify(
        ACTIONS_NOTIFICATION_ID,
        NotificationCompat.Builder(context, ACTIONS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle(title)
            .setContentText("Tap to continue")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build(),
    )
}

private const val ACTIONS_CHANNEL_ID = "nudi_actions"
private const val ACTIONS_NOTIFICATION_ID = 2002

class SetAlarmSkill(private val context: Context) : NudiSkill {
    override val name: String = "set_alarm"
    override val description: String = "Set an alarm at a given time of day."
    override val requiresConfirmation: Boolean = true
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "hour": {"type": "integer", "minimum": 0, "maximum": 23, "description": "Hour in 24h local time."},
            "minute": {"type": "integer", "minimum": 0, "maximum": 59},
            "message": {"type": "string", "description": "Optional alarm label."}
          },
          "required": ["hour", "minute"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
        val args = JSONObject(argumentsJson)
        val hour = args.optInt("hour", -1)
        val minute = args.optInt("minute", 0)
        if (hour !in 0..23 || minute !in 0..59) return SkillResult("Nudi couldn't work out the alarm time", success = false)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            args.optString("message").takeIf { it.isNotBlank() }?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return launchIntent(
            context,
            intent,
            successMessage = "Alarm set for %02d:%02d".format(hour, minute),
            fallbackTitle = "Set alarm %02d:%02d".format(hour, minute),
        )
    }
}

class SetTimerSkill(private val context: Context) : NudiSkill {
    override val name: String = "set_timer"
    override val description: String = "Start a countdown timer."
    override val requiresConfirmation: Boolean = true
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "seconds": {"type": "integer", "minimum": 1, "description": "Timer length in seconds."},
            "message": {"type": "string", "description": "Optional timer label."}
          },
          "required": ["seconds"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
        val args = JSONObject(argumentsJson)
        val seconds = args.optInt("seconds", 0)
        if (seconds <= 0) return SkillResult("Nudi couldn't work out the timer length", success = false)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            args.optString("message").takeIf { it.isNotBlank() }?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return launchIntent(context, intent, "Timer started (${seconds}s)", "Start ${seconds}s timer")
    }
}

class CreateCalendarEventSkill(private val context: Context) : NudiSkill {
    override val name: String = "create_calendar_event"
    override val description: String =
        "Open the calendar with a prefilled new event; the user saves it there. start is local time, ISO format."
    override val requiresConfirmation: Boolean = true
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "title": {"type": "string"},
            "start": {"type": "string", "description": "Local start time, e.g. 2026-07-28T15:00."},
            "duration_minutes": {"type": "integer", "minimum": 1, "description": "Default 60."},
            "location": {"type": "string"}
          },
          "required": ["title", "start"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
        val args = JSONObject(argumentsJson)
        val title = args.optString("title").ifBlank { return SkillResult("The event needs a title", success = false) }
        val start = runCatching {
            LocalDateTime.parse(args.optString("start"), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        }.getOrElse { return SkillResult("Nudi couldn't work out the event time", success = false) }
        val startMillis = start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endMillis = startMillis + args.optInt("duration_minutes", 60) * 60_000L

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            args.optString("location").takeIf { it.isNotBlank() }?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
        }
        return launchIntent(context, intent, "Opening calendar with \"$title\"", "Add event \"$title\"")
    }
}

class OpenUrlSkill(private val context: Context) : NudiSkill {
    override val name: String = "open_url"
    override val description: String = "Open a web address in the browser."
    override val requiresConfirmation: Boolean = true
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "url": {"type": "string", "description": "http or https URL."}
          },
          "required": ["url"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
        val url = JSONObject(argumentsJson).optString("url").trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return SkillResult("Nudi only opens web links", success = false)
        }
        return launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Opening $url", "Open link")
    }
}

class ComposeMessageSkill(private val context: Context) : NudiSkill {
    override val name: String = "compose_message"
    override val description: String =
        "Open a prefilled draft in the messaging app of choice — SMS, email, or WhatsApp. Nothing is sent; the user reviews and sends."
    override val requiresConfirmation: Boolean = true
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "channel": {"type": "string", "enum": ["sms", "email", "whatsapp"]},
            "recipient": {"type": "string", "description": "Phone number for sms/whatsapp, address for email."},
            "subject": {"type": "string", "description": "Email subject."},
            "body": {"type": "string", "description": "The message text."}
          },
          "required": ["channel", "body"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
        val args = JSONObject(argumentsJson)
        val body = args.optString("body")
        val recipient = args.optString("recipient").trim()
        val intent = when (args.optString("channel")) {
            "email" -> Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:${Uri.encode(recipient)}")
                putExtra(Intent.EXTRA_SUBJECT, args.optString("subject"))
                putExtra(Intent.EXTRA_TEXT, body)
            }
            "whatsapp" -> {
                val phone = recipient.filter { it.isDigit() }
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$phone?text=${Uri.encode(body)}"))
            }
            else -> Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(recipient)}")
                putExtra("sms_body", body)
            }
        }
        return launchIntent(context, intent, "Opening a draft to review", "Open message draft")
    }
}
