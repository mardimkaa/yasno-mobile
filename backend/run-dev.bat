@echo off
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
set PATH=%JAVA_HOME%\bin;%PATH%
set DATABASE_URL=jdbc:postgresql://localhost:5432/yasno
set DATABASE_USER=yasno
set DATABASE_PASSWORD=yasno_local_dev_password
set JWT_SECRET=local-dev-jwt-secret-min-32-chars-only!!
set MAIL_DELIVERY_MODE=logging
set CORS_ALLOWED_HOSTS=localhost
set PORT=8080
"D:\StudioProjects\SSS-main-V2\backend\gradlew.bat" -p "D:\StudioProjects\SSS-main-V2\backend" run -Pdevelopment
