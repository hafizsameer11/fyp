package com.fyp.teacher

import android.content.Context
import com.fyp.teacher.data.local.TokenStore
import com.fyp.teacher.data.remote.ApiService
import com.fyp.teacher.data.remote.NetworkModule

class AppContainer(context: Context) {
    val tokenStore = TokenStore(context.applicationContext)
    val api: ApiService = NetworkModule.retrofit().create(ApiService::class.java)
}
