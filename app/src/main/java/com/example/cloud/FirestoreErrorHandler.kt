package com.example.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    GET,
    LIST,
    WRITE
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String
): Throwable {
    val auth = Firebase.auth
    val user = auth.currentUser

    val providerDataJson = JSONArray()
    user?.providerData?.forEach { info ->
        providerDataJson.put(
            JSONObject().apply {
                put("providerId", info.providerId)
                put("displayName", info.displayName)
                put("email", info.email)
                put("photoUrl", info.photoUrl?.toString())
            }
        )
    }

    val errInfoJson = JSONObject().apply {
        put("error", error.localizedMessage ?: error.message ?: "Unknown Firestore error")
        put("code", (error as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN")
        put("operationType", operationType.name.lowercase())
        put("path", path)
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid)
                put("email", user?.email)
                put("emailVerified", user?.isEmailVerified)
                put("isAnonymous", user?.isAnonymous)
                put("tenantId", user?.tenantId)
                put("providerInfo", providerDataJson)
            }
        )
    }.toString()

    Log.e("FirestoreError", errInfoJson, error)
    return Exception("Firestore Error ($operationType at $path): ${error.localizedMessage ?: error.message}", error)
}
