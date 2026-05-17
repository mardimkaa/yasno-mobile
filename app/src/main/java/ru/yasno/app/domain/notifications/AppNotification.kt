package ru.yasno.app.domain.notifications

data class AppNotification(
    val id: String,
    val title: String,
    val body: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val targetType: String = "",
    val targetId: String = "",
    val shownAt: Long? = null,
)

enum class NotificationStatusFilter(val queryValue: String) {
    ALL("all"),
    UNREAD("unread"),
    READ("read"),
}
