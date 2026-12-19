package com.pagewise.reader.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pagewise.reader.data.Book
import com.pagewise.reader.data.Stats
import com.pagewise.reader.data.Word

class AppState {
    var books by mutableStateOf<List<Book>>(emptyList())
    var stats by mutableStateOf<Stats?>(null)
    var words by mutableStateOf<List<Word>>(emptyList())
    var loaded by mutableStateOf(false)
}
