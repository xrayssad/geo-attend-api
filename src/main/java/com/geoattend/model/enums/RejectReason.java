package com.geoattend.model.enums;

/** Why a check-in / check-out attempt was refused. Stored in the audit log. */
public enum RejectReason {
    OUTSIDE_GEOFENCE,
    LOW_ACCURACY,
    STALE_POSITION,
    IMPOSSIBLE_TRAVEL,
    DEVICE_MISMATCH,
    IP_NOT_ALLOWED,
    NO_OFFICE_CONFIGURED,
    ALREADY_CHECKED_IN,
    ALREADY_CHECKED_OUT,
    NOT_CHECKED_IN,
    ACCOUNT_INACTIVE
}
