package com.connectr.app.entity;

import jakarta.persistence.Embeddable;

@Embeddable
public class GeoLocation {
    private double latitude;
    private double longitude;

    public GeoLocation() {}

    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }

    public void setLatitude(double latitude) { this.latitude = latitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
}
