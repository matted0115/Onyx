package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun `app name matches Onyx`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Onyx", appName)
  }

  @Test
  fun `firebase options and app initialize from resources`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val options = FirebaseOptions.fromResource(context)
    assertNotNull("FirebaseOptions.fromResource(context) returned null — google_app_id missing!", options)
    assertEquals("gen-lang-client-0372004931", options?.projectId)
    configureAppCheck(context, null)
    assertNotNull(FirebaseApp.getInstance())
  }
}
