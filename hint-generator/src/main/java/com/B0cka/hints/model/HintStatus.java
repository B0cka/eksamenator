package com.B0cka.hints.model;

/** task_hints.status (CHECK ck_task_hints_status). Фронту отдаются только VERIFIED. */
public enum HintStatus {
    /** Критик не дал вердикт — ждёт повторной проверки или человека. */
    PENDING,
    /** Критик: верно и без спойлера. */
    VERIFIED,
    /** Спойлер или ошибка — ждёт человека. */
    FLAGGED
}
