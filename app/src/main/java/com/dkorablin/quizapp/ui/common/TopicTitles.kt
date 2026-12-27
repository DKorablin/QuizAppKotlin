package com.dkorablin.quizapp.ui.common

import android.content.Context
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.dao.TopicDetails

/**
 * Названия тем для выпадающего списка. Одинаковые названия бывают у тем разных языков,
 * тогда к названию добавляется язык.
 */
fun Context.topicTitles(topics: List<TopicDetails>): List<String> = topics.map { item ->
    val name = item.topic.name
    if (topics.count { it.topic.name == name } == 1) {
        name
    } else {
        getString(R.string.test_topic_with_language, name, item.languageName ?: getString(R.string.topic_no_language))
    }
}
