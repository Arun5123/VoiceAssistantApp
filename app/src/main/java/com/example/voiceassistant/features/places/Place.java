package com.example.voiceassistant.features.places;

/** A named point on the map, optionally with its distance from the user. */
public final class Place {
    public final String name;
    public final double lat;
    public final double lon;
    /** Metres from the user, or -1 when unknown. */
    public final double distance;

    public Place(String name, double lat, double lon, double distance) {
        this.name = name;
        this.lat = lat;
        this.lon = lon;
        this.distance = distance;
    }

    public Place(String name, double lat, double lon) {
        this(name, lat, lon, -1);
    }

    Place withDistanceFrom(double fromLat, double fromLon) {
        return new Place(name, lat, lon, GeoMath.distanceMeters(fromLat, fromLon, lat, lon));
    }

    /** Navigation target: exact coordinates beat a name Maps might resolve elsewhere. */
    String navigationTarget() {
        return GeoMath.latLon(lat, lon);
    }

    @Override
    public String toString() {
        return name + " (" + lat + "," + lon + ")";
    }
}
