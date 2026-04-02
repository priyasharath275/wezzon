package com.umn.wezzon.data

import com.google.android.gms.maps.model.LatLng

data class CarOverlayConfig(
    val scale: Float = 1f,        // relative to a base dp size in UI
    val xRatio: Float = 0.5f,      // 0..1 (left..right) within displayed map image
    val yRatio: Float = 0.5f,      // 0..1 (top..bottom) within displayed map image
    val rotationDeg: Float = 0f    // 0..360
)

data class ChargerOverlayConfig(
    val scale: Float = 1f,
    val xRatio: Float = 0.5f,
    val yRatio: Float = 0.5f,
    val rotationDeg: Float = 0f
)

data class ParkingLevel(
    val id: String,
    val label: String,
    val mapImageName: String,
    val carOverlayConfig: CarOverlayConfig? = null,
    val chargerOverlayConfig: ChargerOverlayConfig? = null
)

data class BoundaryArea(
    val id: String,
    val name: String,
    val points: List<LatLng>,
    val availableChargers: Int,
    val address: String,
    val defaultMapImageName: String? = null,
    val levels: List<ParkingLevel> = emptyList()
)

/**
 * Temporary in-app data source.
 * Replace this with a server-driven source later.
 */
object Data {

    val boundaryAreas: List<BoundaryArea> = listOf(
        BoundaryArea(
            id = "parking_lot_1",
            name = "Parking Lot 1",
            points = listOf(
                LatLng(44.980165190935324, -93.22875611964479),
                LatLng(44.980128618934614, -93.22828640014052),
                LatLng(44.9798611038267,   -93.22708745270704),
                LatLng(44.97981035170598,  -93.22708074718687),
                LatLng(44.97978378983097,  -93.22693322568826),
                LatLng(44.97971501349028,  -93.22692584961332),
                LatLng(44.97974157539714,  -93.22708678215729),
                LatLng(44.97905315849042,  -93.22708764366186),
                LatLng(44.979245495196146, -93.22771480837862),
                LatLng(44.97885842398045,  -93.2280271157958),
                LatLng(44.979183748199844, -93.22885001823714),
                LatLng(44.97913536710383,  -93.22889762744808),
                LatLng(44.97918801711812,  -93.22903240845363),
                LatLng(44.97924351302676,  -93.22899217531764),
                LatLng(44.97939292482529,  -93.22936835513153)
            ),
            availableChargers = 8,
            address = "UMN Lot 37, Minneapolis, MN 55455",
            defaultMapImageName = "parking1map"
        ),
        BoundaryArea(
            id = "parking_lot_2",
            name = "Parking Lot 2",
            points = listOf(
                LatLng(44.99152360258186, -93.2141517217473),
                LatLng(44.99153315080453, -93.2127549163517),
                LatLng(44.99110530938096, -93.21275278994626),
                LatLng(44.99109014323695, -93.21415052948952),
            ),
            availableChargers = 1,
            address = "Lot C, 29th Ave SE, Minneapolis, MN 55414",
            defaultMapImageName = "parking2map"
        ),
        BoundaryArea(
            id = "parking_lot_3",
            name = "Parking Lot 3",
            points = listOf(
                LatLng(44.97461532390482, -93.23049296088074),
                LatLng(44.974607559136835, -93.23175078923231),
                LatLng(44.973842887571344, -93.23175117124838),
                LatLng(44.97385843105995, -93.23048216341184),
            ),
            availableChargers = 1,
            address = "501 SE Washington Ave, Minneapolis, MN 55455",
            defaultMapImageName = "parking3map",
            levels = listOf(
                ParkingLevel(
                    id = "level_2",
                    label = "Level 2",
                    mapImageName = "parking3map_level_2"
                )
            )
        ),
        BoundaryArea(
            id = "parking_lot_4",
            name = "Parking Lot 4",
            points = listOf(
                LatLng(44.971119443743305, -93.21367132259508),
                LatLng(44.9707424380401, -93.21396279892541),
                LatLng(44.97066827348029, -93.21379529732074),
                LatLng(44.97105360569132, -93.21347396771178),
            ),
            availableChargers = 2,
            address = "Zef Charging Station, 30th Ave SE, Minneapolis, MN 55414",
            defaultMapImageName = "parking4map",
            levels = listOf(
                ParkingLevel(
                    id = "curbside",
                    label = "Curbside",
                    mapImageName = "parking4map"
                )
            )
        )
    )

    val carOverlayDefaults: Map<String, CarOverlayConfig> = mapOf(
        "parking_lot_1" to CarOverlayConfig(
            scale = 0.2f,
            xRatio = 0.5054f,
            yRatio = 0.4855f,
            rotationDeg = 269.8f
        ),
        "parking_lot_2" to CarOverlayConfig(
            scale = 0.6101f,
            xRatio = 0.0855f,
            yRatio = 0.3815f,
            rotationDeg = 0f
        ),
        "parking_lot_3" to CarOverlayConfig(
            scale = 0.6101f,
            xRatio = 0.0855f,
            yRatio = 0.3815f,
            rotationDeg = 0f
        ),
        "parking_lot_4" to CarOverlayConfig(
            scale = 0.6101f,
            xRatio = 0.0855f,
            yRatio = 0.3815f,
            rotationDeg = 0f
        )
    )

    val chargerOverlayDefaults: Map<String, ChargerOverlayConfig> = mapOf(
        "parking_lot_1" to ChargerOverlayConfig(
            scale = 0.2108f,
            xRatio = 0.4203f,
            yRatio = 0.8581f,
            rotationDeg = 0f
        ),
        "parking_lot_2" to ChargerOverlayConfig(
            scale = 0.5688f,
            xRatio = 0.0812f,
            yRatio = 0.1130f,
            rotationDeg = 0f
        ),
        "parking_lot_3" to ChargerOverlayConfig(
            scale = 0.5688f,
            xRatio = 0.0812f,
            yRatio = 0.1130f,
            rotationDeg = 0f
        ),
        "parking_lot_4" to ChargerOverlayConfig(
            scale = 0.5688f,
            xRatio = 0.0812f,
            yRatio = 0.1130f,
            rotationDeg = 0f
        )
    )
}
