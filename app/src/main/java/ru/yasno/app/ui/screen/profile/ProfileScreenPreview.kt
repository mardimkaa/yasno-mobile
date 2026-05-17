package ru.yasno.app.ui.screen.profile

import androidx.compose.runtime.Composable
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.data.SampleData
import ru.yasno.app.ui.preview.DevicePreviews
import ru.yasno.app.ui.theme.YasnoTheme

@DevicePreviews
@Composable
internal fun ProfileScreenPreview() {
    YasnoTheme {
        ProfileContent(
            uiState =
                ProfileUiState(
                    user =
                        AuthUser(
                            id = "preview",
                            email = "user@example.com",
                            firstName = "Анна",
                            lastName = "Примерова",
                            middleName = "Сергеевна",
                            university = "Университет Наук",
                            faculty = "Факультет ИТ",
                            specialty = "Информатика",
                            yearOfStudy = 3,
                            about = "Секретарь студенческого научного общества",
                        ),
                    isLoggedIn = true,
                    registeredEvents = SampleData.events.take(2),
                    joinedSnoList = SampleData.snoList.take(1),
                    subscribedSnoList = SampleData.snoList.drop(1).take(1),
                ),
        )
    }
}

@DevicePreviews
@Composable
internal fun ProfileScreenEditPreview() {
    YasnoTheme {
        ProfileContent(
            uiState =
                ProfileUiState(
                    user =
                        AuthUser(
                            id = "preview",
                            email = "user@example.com",
                            firstName = "Анна",
                            lastName = "Примерова",
                            about = "Секретарь студенческого научного общества",
                        ),
                    isLoggedIn = true,
                ),
        )
    }
}
