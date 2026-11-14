package com.torquebook.equipment;

import com.torquebook.domain.Equipment;

/** What retiring did: the retired machine and how many open tasks were cancelled with it. */
public record RetireResult(Equipment equipment, int cancelledTasks) {
}
