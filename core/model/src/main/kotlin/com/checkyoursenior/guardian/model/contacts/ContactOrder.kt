package com.checkyoursenior.guardian.model.contacts

fun List<SavedContact>.movedBy(contact: SavedContact, places: Int): List<String> {
    val ids = map { it.target.id }
    val from = ids.indexOf(contact.target.id)
    if (from < 0) return ids

    val to = (from + places).coerceIn(indices)
    return ids.toMutableList().apply { add(to, removeAt(from)) }
}
