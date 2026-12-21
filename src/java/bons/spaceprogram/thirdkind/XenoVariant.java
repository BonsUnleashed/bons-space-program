package bons.spaceprogram.thirdkind;

/** The legacy specimens' colour/pattern variant (2.6.0: chosen at birth, a growth vat passes XenoVariantSeed). The
 *  renderer reads it through this interface (2.5.0, when the Bellback and Veilwing were Ice and Fire mobs; 2.6.10 they are
 *  XenoMounts, and Thornback, a Horse, still needs the interface). */
interface XenoVariant {
    int xenoVariant();
    void setXenoVariant(int n);
}
