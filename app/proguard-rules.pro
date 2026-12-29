# jsoup optionally uses re2j, which the app does not ship.
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
# readability4j logs through slf4j, which stays silent without a logger.
-dontwarn org.slf4j.**
