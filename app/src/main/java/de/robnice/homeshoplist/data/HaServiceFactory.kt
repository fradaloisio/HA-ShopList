package de.robnice.homeshoplist.data

import de.robnice.homeshoplist.BuildConfig
import de.robnice.homeshoplist.util.Debug
import de.robnice.homeshoplist.util.normalizeHaUrl
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

object HaServiceFactory {

    fun create(baseUrl: String): HaApi {

        val normalizedBaseUrl = normalizeHaUrl(baseUrl)

        Debug.log("BASE URL: $normalizedBaseUrl")

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = HaOkHttpFactory.newBuilder()
            .addInterceptor(logging)
            .build()

        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .client(client)
            .build()

        return retrofit.create(HaApi::class.java)
    }

}
