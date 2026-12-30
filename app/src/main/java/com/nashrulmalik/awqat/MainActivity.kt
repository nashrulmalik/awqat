package com.nashrulmalik.awqat

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.nashrulmalik.awqat.alarm.AlarmActivity
import com.nashrulmalik.awqat.alarm.AlarmService
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme

// AppCompatActivity, because it applies the in-app language below Android 13.
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AwqatTheme { AwqatRoot() } }
    }

    override fun onResume() {
        super.onResume()
        // Also picks up permissions granted, or a language chosen, while the app was away.
        refresh(this, foreground = true)
        // Without notifications this is the only way to reach a ringing alarm.
        if (AlarmService.ringing.value != null) startActivity(Intent(this, AlarmActivity::class.java))
    }
}
