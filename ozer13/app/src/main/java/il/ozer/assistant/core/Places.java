package il.ozer.assistant.core;

/** הערים לזמני היום והאפשרויות להדלקת נרות - לממשק (החישוב עצמו ב-Zmanim). */
public final class Places {
    private Places() {
    }

    public static String[] cities() {
        return Zmanim.cityNames();
    }

    public static int count() {
        return Zmanim.CITIES.length;
    }

    public static String city(int index) {
        return Zmanim.city(index).name;
    }

    public static String[] candleOptions() {
        return Zmanim.CANDLE_NAMES.clone();
    }

    /** {רוחב, אורך} של עיר מהרשימה לפי השם ("ירושלים" = מרכז העיר), או null. */
    public static double[] coords(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) return null;
        Zmanim.City first = null;
        for (Zmanim.City c : Zmanim.CITIES) {
            if (c.name.equals(n)) return new double[]{c.lat, c.lon};
            int dash = c.name.indexOf(" - ");
            if (dash > 0 && c.name.substring(0, dash).equals(n)) {
                if (c.name.contains("מרכז")) return new double[]{c.lat, c.lon};
                if (first == null) first = c;
            }
        }
        return first == null ? null : new double[]{first.lat, first.lon};
    }

    /** {אינדקס העיר הקרובה, מרחק בק"מ}. */
    public static double[] nearest(double lat, double lon) {
        int best = 0;
        double bestKm = Double.MAX_VALUE;
        for (int i = 0; i < Zmanim.CITIES.length; i++) {
            double km = km(lat, lon, Zmanim.CITIES[i].lat, Zmanim.CITIES[i].lon);
            if (km < bestKm) {
                bestKm = km;
                best = i;
            }
        }
        return new double[]{best, bestKm};
    }

    static double km(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371, dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
