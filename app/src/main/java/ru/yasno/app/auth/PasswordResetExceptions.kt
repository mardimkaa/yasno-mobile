package ru.yasno.app.auth

class InvalidPasswordResetTokenException :
    IllegalStateException("Некорректная ссылка для сброса пароля")

class ExpiredPasswordResetTokenException :
    IllegalStateException("Ссылка для сброса пароля устарела или уже использована")
