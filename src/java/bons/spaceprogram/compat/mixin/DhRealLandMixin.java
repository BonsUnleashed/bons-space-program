package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.DhFarView;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataSourceProviderV2;
import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataUpdaterV2;
import com.seibel.distanthorizons.core.file.structure.ISaveStructure;
import com.seibel.distanthorizons.core.level.IDhLevel;
import java.io.IOException;
import java.sql.SQLException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 2.14.0 (bug sweep T22): the land Distant Horizons makes itself no longer replaces what it stored of real chunks. It makes land
 * for a whole section of 4 x 4 chunks as soon as a part of it is missing, without looking at chunks that are loaded and not saved
 * yet, and its store takes whatever is as finished as what is there: whoever arrived within view of a wonder that nobody had seen
 * before got its nearest chunks stored as they are, and seconds later as bare ground. They stayed bare from afar for good, because
 * Distant Horizons (and DhFarView) knew those chunks as stored. See {@link DhFarView#land}. Checked against 3.3.2 and
 * 3.5.0 only (Upstream.ONLY_IN).
 */
@Mixin(targets = "com.seibel.distanthorizons.core.file.fullDatafile.GeneratedFullDataSourceProvider", remap = false)
public abstract class DhRealLandMixin extends FullDataSourceProviderV2 {
    private DhRealLandMixin(IDhLevel level, ISaveStructure files) throws SQLException, IOException {
        super(level, files);
    }

    @Redirect(method = "onWorldGenTaskComplete(Ljava/lang/Long;Lcom/seibel/distanthorizons/core/generation/tasks/DataSourceRetrievalResult;Ljava/lang/Throwable;)V",
            at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/file/fullDatafile/V2/FullDataUpdaterV2;updateDataSource(Lcom/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2;)V"),
            remap = false)
    private void bsp_compat$keepReal(FullDataUpdaterV2 updater, FullDataSourceV2 land) {
        DhFarView.land(this.level, this.repo, updater, land);
    }
}
