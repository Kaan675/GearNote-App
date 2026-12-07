package com.Lumos.gearnote

import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker

// Geçmişte yapılmış bir işin tarihi (parça takılma, bakım yapıldığı gün) için takvim sınırı:
// bugünden sonraki günler gri görünür ve seçilemez, takvim bu ayda biter (ileri aylara geçilemez).
// Kullanım: MaterialDatePicker.Builder.datePicker().setCalendarConstraints(gecmisTarihSiniri())
fun gecmisTarihSiniri(): CalendarConstraints =
    CalendarConstraints.Builder()
        .setValidator(DateValidatorPointBackward.now())
        .setEnd(MaterialDatePicker.todayInUtcMilliseconds())
        .build()
