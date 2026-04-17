package com.example.sdkcollectorlab.data

fun ExperimentSpec.addExtraParam(): ExperimentSpec = copy(
    extras = extras + KeyValueParam(),
)

fun ExperimentSpec.updateExtraParamKey(index: Int, key: String): ExperimentSpec = copy(
    extras = extras.mapIndexed { currentIndex, param ->
        if (currentIndex == index) {
            param.copy(key = key)
        } else {
            param
        }
    },
)

fun ExperimentSpec.updateExtraParamValue(index: Int, value: String): ExperimentSpec = copy(
    extras = extras.mapIndexed { currentIndex, param ->
        if (currentIndex == index) {
            param.copy(value = value)
        } else {
            param
        }
    },
)

fun ExperimentSpec.removeExtraParam(index: Int): ExperimentSpec = copy(
    extras = extras.filterIndexed { currentIndex, _ -> currentIndex != index },
)

fun ExperimentSpec.addWatchField(): ExperimentSpec = copy(
    watchFields = watchFields + "",
)

fun ExperimentSpec.updateWatchField(index: Int, value: String): ExperimentSpec = copy(
    watchFields = watchFields.mapIndexed { currentIndex, field ->
        if (currentIndex == index) {
            value
        } else {
            field
        }
    },
)

fun ExperimentSpec.removeWatchField(index: Int): ExperimentSpec = copy(
    watchFields = watchFields.filterIndexed { currentIndex, _ -> currentIndex != index },
)

fun ExperimentSpec.extrasAsMap(): Map<String, String> {
    return extras
        .filter { it.key.isNotBlank() }
        .associate { it.key.trim() to it.value }
}
