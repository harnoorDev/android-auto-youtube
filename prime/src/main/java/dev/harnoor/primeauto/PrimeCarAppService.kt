package dev.harnoor.primeauto

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

class PrimeCarAppService : CarAppService() {
    // ponytail: accepts any host, fine for a sideloaded personal app
    override fun createHostValidator() = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession() = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = PrimeScreen(carContext)
    }
}

/** Shown over the player when Amazon asks to sign in: the car has no keyboard. */
internal class SignInScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): Template =
        MessageTemplate.Builder(carContext.getString(R.string.sign_in_on_phone))
            .setTitle(carContext.getString(R.string.sign_in_on_phone_title))
            .setHeaderAction(Action.BACK)
            .build()
}
