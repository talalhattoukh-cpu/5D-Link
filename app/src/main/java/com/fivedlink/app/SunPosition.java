package com.fivedlink.app;

final class SunPosition {
    final double elevation;
    final double azimuth;

    private SunPosition(double elevation, double azimuth) {
        this.elevation = elevation;
        this.azimuth = azimuth;
    }

    // NOAA solar equations. Elevation is geometric, without atmospheric refraction.
    static SunPosition at(long timeMillis, double latitude, double longitude) {
        double julianDay = timeMillis / 86400000.0 + 2440587.5;
        double century = (julianDay - 2451545) / 36525;
        double meanLongitude = (280.46646 + century * (36000.76983 + century * 0.0003032)) % 360;
        double meanAnomaly = 357.52911 + century * (35999.05029 - 0.0001537 * century);
        double eccentricity = 0.016708634 - century * (0.000042037 + 0.0000001267 * century);
        double center = Math.sin(Math.toRadians(meanAnomaly)) * (1.914602 - century * (0.004817 + 0.000014 * century))
                + Math.sin(Math.toRadians(2 * meanAnomaly)) * (0.019993 - 0.000101 * century)
                + Math.sin(Math.toRadians(3 * meanAnomaly)) * 0.000289;
        double apparentLongitude = meanLongitude + center - 0.00569
                - 0.00478 * Math.sin(Math.toRadians(125.04 - 1934.136 * century));
        double obliquity = 23 + (26 + (21.448 - century * (46.815 + century * (0.00059 - century * 0.001813))) / 60) / 60;
        obliquity += 0.00256 * Math.cos(Math.toRadians(125.04 - 1934.136 * century));
        double declination = Math.asin(Math.sin(Math.toRadians(obliquity))
                * Math.sin(Math.toRadians(apparentLongitude)));
        double y = Math.pow(Math.tan(Math.toRadians(obliquity / 2)), 2);
        double longitudeRadians = Math.toRadians(meanLongitude);
        double anomalyRadians = Math.toRadians(meanAnomaly);
        double equationOfTime = 4 * Math.toDegrees(y * Math.sin(2 * longitudeRadians)
                - 2 * eccentricity * Math.sin(anomalyRadians)
                + 4 * eccentricity * y * Math.sin(anomalyRadians) * Math.cos(2 * longitudeRadians)
                - 0.5 * y * y * Math.sin(4 * longitudeRadians)
                - 1.25 * eccentricity * eccentricity * Math.sin(2 * anomalyRadians));
        double utcMinutes = Math.floorMod(timeMillis, 86400000L) / 60000.0;
        double solarMinutes = (utcMinutes + equationOfTime + 4 * longitude + 1440) % 1440;
        double hourAngle = Math.toRadians(solarMinutes / 4 - 180);
        double latitudeRadians = Math.toRadians(latitude);
        double sineElevation = Math.sin(latitudeRadians) * Math.sin(declination)
                + Math.cos(latitudeRadians) * Math.cos(declination) * Math.cos(hourAngle);
        double elevation = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, sineElevation))));
        double azimuth = (Math.toDegrees(Math.atan2(Math.sin(hourAngle),
                Math.cos(hourAngle) * Math.sin(latitudeRadians)
                        - Math.tan(declination) * Math.cos(latitudeRadians))) + 180) % 360;
        return new SunPosition(elevation, azimuth);
    }
}
