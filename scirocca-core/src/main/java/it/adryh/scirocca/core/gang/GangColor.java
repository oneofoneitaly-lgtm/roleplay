package it.adryh.scirocca.core.gang;

/** I colori che si possono scegliere alla fondazione: nome della gang nei menu e nella HUD. */
public enum GangColor {

    ROSSO("Rosso", "#E5383B"),
    ARANCIO("Arancio", "#FF8A2B"),
    GIALLO("Giallo", "#FFD23F"),
    VERDE("Verde", "#3ECF6B"),
    AZZURRO("Azzurro", "#3FC1FF"),
    VIOLA("Viola", "#A855F7"),
    BIANCO("Bianco", "#E9ECEF"),
    NERO("Nero", "#565B66");

    private final String label;
    private final String hex;

    GangColor(String label, String hex) {
        this.label = label;
        this.hex = hex;
    }

    public String label() {
        return label;
    }

    public String hex() {
        return hex;
    }

    public int rgb() {
        return Integer.parseInt(hex.substring(1), 16);
    }

    /** Il colore con questo codice; {@link #ARANCIO} se il valore salvato non è più valido. */
    public static GangColor fromHex(String hex) {
        for (GangColor color : values()) {
            if (color.hex.equalsIgnoreCase(hex)) {
                return color;
            }
        }
        return ARANCIO;
    }
}
