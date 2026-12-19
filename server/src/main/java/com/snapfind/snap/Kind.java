package com.snapfind.snap;

/** What a snap shows. */
public enum Kind {
    RECEIPT("Receipts"), TICKET("Tickets"), TIMETABLE("Timetables"), CHAT("Chats"), CODE("Code"), NOTE("Notes"), OTHER("Everything else");

    public final String label;

    Kind(String label) {
        this.label = label;
    }
}
