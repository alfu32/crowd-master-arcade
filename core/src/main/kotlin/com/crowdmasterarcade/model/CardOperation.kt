package com.crowdmasterarcade.model

enum class CardOperation {
    PLUS,
    MINUS,
    TIMES,
    DIV
}

enum class CardTarget {
    MANPOWER,
    FIREPOWER,
    BULLET_POWER,
    SOLDIER_LIFE,
    BULLET_RANGE,
    UNIT,
    WEAPON,
    /** A charge of air or artillery support, spent when the player calls it. */
    STRIKE,
    MEDIC,
    PRIEST,
    SUPPLY
}
