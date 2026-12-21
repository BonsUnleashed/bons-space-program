package bons.spaceprogram.wildlife;

// Generated with the fitted walking and running cycles by wildlife/stride.cjs.
final class Stride {
    static double groundSpeed(String id, int motion) {
        return switch (id) {
            case "firn_auger" -> motion==5 ? 0.0297969 : motion==2 ? 0.1022349 : 0.0820759;
            case "tarn_candelabra" -> motion==5 ? 0.0575289 : motion==2 ? 0.1973854 : 0.1584643;
            case "cornice_reaver" -> motion==5 ? 0.0244948 : motion==2 ? 0.0938573 : 0.0753503;
            case "fanhoof" -> motion==5 ? 0.0371442 : motion==2 ? 0.1274440 : 0.1023142;
            case "snow_flute" -> motion==5 ? 0.0221017 : motion==2 ? 0.0719405 : 0.0577550;
            case "moraine_tusker" -> motion==5 ? 0.0426997 : motion==2 ? 0.1369513 : 0.1099468;
            case "keel_diver" -> motion==5 ? 0.0209665 : motion==2 ? 0.0682454 : 0.0547885;
            case "icebreak_maul" -> motion==5 ? 0.0272958 : motion==2 ? 0.0875463 : 0.0702837;
            case "quiltling" -> motion==5 ? 0.0155233 : motion==2 ? 0.0497881 : 0.0399707;
            case "scarlet_cleaver" -> motion==5 ? 0.0338358 : motion==2 ? 0.1101348 : 0.0884181;
            case "fumarole_boar" -> motion==5 ? 0.0204508 : motion==2 ? 0.0655922 : 0.0526586;
            case "mare_scythe" -> motion==5 ? 0.0125493 : motion==2 ? 0.0269700 : 0.0216520;
            case "ferric_racer" -> motion==5 ? 0.0272951 : motion==2 ? 0.0888447 : 0.0713261;
            case "frost_shard" -> motion==5 ? 0.0131304 : motion==2 ? 0.0282187 : 0.0226545;
            case "lodestone_tick" -> motion==5 ? 0.0120078 : motion==2 ? 0.0258062 : 0.0207176;
            case "hemophage" -> motion==5 ? 0.0237615 : motion==2 ? 0.0510664 : 0.0409970;
            case "caustic_culture" -> motion==5 ? 0.0237615 : motion==2 ? 0.0510664 : 0.0409970;
            case "husk_colony" -> motion==5 ? 0.0157951 : motion==2 ? 0.0339456 : 0.0272521;
            default -> 0.0;
        };
    }
}
