package com.calendar.io.data

import com.calendar.io.model.PollOption
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.UUID

object ChatExtrasHelper {

    fun parseReactions(doc: DocumentSnapshot): Map< String, List< String > > {
        val raw = doc.get("reactions") as? Map< *, * > ?: return emptyMap()
        val out = LinkedHashMap< String, List< String > >()
        for ((k, v) in raw) {
            val emoji = k?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val users = (v as? List< * >)?.mapNotNull { it?.toString()?.takeIf { id -> id.isNotBlank() } } ?: emptyList()
            if (users.isNotEmpty()) out[emoji] = users
        }
        return out
    }

    fun parsePollOptions(doc: DocumentSnapshot): List< PollOption > {
        val rawList = doc.get("pollOptions") as? List< * > ?: return emptyList()
        return rawList.mapIndexedNotNull { index, item ->
            val map = item as? Map< *, * > ?: return@mapIndexedNotNull null
            val text = map["text"]?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return@mapIndexedNotNull null
            val id = map["id"]?.toString()?.takeIf { it.isNotBlank() } ?: "opt_$index"
            val voters = (map["voterIds"] as? List< * >)?.mapNotNull { it?.toString() } ?: emptyList()
            PollOption(id = id, text = text, voterIds = voters)
        }
    }

    fun buildPollOptionsPayload(options: List< String >): List< Map< String, Any > > {
        val clean = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val list = ArrayList< Map< String, Any > >()
        for (i in clean.indices) {
            val item = HashMap< String, Any >()
            item["id"] = "opt_" + i + "_" + UUID.randomUUID().toString().take(4)
            item["text"] = clean[i]
            item["voterIds"] = ArrayList< String >()
            list.add(item)
        }
        return list
    }

    suspend fun toggleReaction(firestore: FirebaseFirestore?, docRef: DocumentReference?, emoji: String, userId: String) {
        if (firestore == null || docRef == null) return
        runCatching {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                val rawMap = snap.get("reactions") as? Map< *, * > ?: emptyMap< Any, Any >()
                val mutableMap = HashMap< String, List< String > >()
                for ((k, v) in rawMap) {
                    val key = k?.toString() ?: continue
                    val users = (v as? List< * >)?.mapNotNull { it?.toString() } ?: emptyList()
                    if (users.isNotEmpty()) mutableMap[key] = users
                }
                val current = mutableMap[emoji].orEmpty()
                val next = if (current.contains(userId)) current - userId else (current + userId).distinct()
                if (next.isEmpty()) mutableMap.remove(emoji) else mutableMap[emoji] = next
                tx.update(docRef, "reactions", mutableMap)
            }.await()
        }
    }

    suspend fun votePoll(firestore: FirebaseFirestore?, docRef: DocumentReference?, optionId: String, userId: String) {
        if (firestore == null || docRef == null) return
        runCatching {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                val rawOptions = snap.get("pollOptions") as? List< * > ?: return@runTransaction
                val updated = ArrayList< Map< String, Any > >()
                for (idx in rawOptions.indices) {
                    val map = rawOptions[idx] as? Map< *, * > ?: continue
                    val id = map["id"]?.toString() ?: "opt_$idx"
                    val text = map["text"]?.toString() ?: ""
                    val voters = (map["voterIds"] as? List< * >)?.mapNotNull { it?.toString() } ?: emptyList()
                    val nextVoters = if (id == optionId) {
                        if (voters.contains(userId)) voters - userId else (voters + userId).distinct()
                    } else {
                        voters - userId
                    }
                    val item = HashMap< String, Any >()
                    item["id"] = id
                    item["text"] = text
                    item["voterIds"] = nextVoters
                    updated.add(item)
                }
                tx.update(docRef, "pollOptions", updated)
            }.await()
        }
    }
}
