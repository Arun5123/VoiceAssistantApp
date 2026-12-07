package com.example.voiceassistant.features.wishes;

import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;

import java.util.Collection;

/** One person to wish: the contact, how the user is related to them and what to call them. Pure Java. */
public final class Target {
    public final Contact contact;
    /** Full contact name: "Lakshmi Kumar". */
    public final String name;
    public final Relation relation;
    /** "Amma" / "Ravi". */
    public final String address;
    /** "அம்மா" / "Ravi". */
    public final String addressTamil;
    /** Age they turn / years married, or -1. */
    public final int years;

    public Target(Contact contact, String name, Relation relation, String address, String addressTamil, int years) {
        this.contact = contact;
        this.name = name;
        this.relation = relation;
        this.address = address;
        this.addressTamil = addressTamil;
        this.years = years;
    }

    /** From the contact and the nicknames the user gave them ("amma", "my wife"). */
    public static Target of(Contact contact, Collection<String> aliases, int years) {
        String name = contact.getName() == null ? "" : contact.getName();
        String first = ContactDates.firstName(name);
        return new Target(contact, name, Relation.best(aliases), Relation.address(aliases, first, false),
                Relation.address(aliases, first, true), years);
    }

    public String address(boolean tamil) {
        return tamil ? addressTamil : address;
    }

    public WishWriter.Recipient recipient(boolean tamil) {
        return new WishWriter.Recipient(address(tamil), relation.tone, years);
    }

    /** "him"/"her" is unknown, so: "Amma", "Ravi". */
    public String shortName() {
        return address.isEmpty() ? name : address;
    }
}
