package nodomain.freeyourgadget.gadgetbridge.util;

import java.util.List;

import nodomain.freeyourgadget.gadgetbridge.model.DeviceType;

/** Models enabled in Daytess. Active and Pro variants are intentionally separate devices. */
public final class OpenBandDeviceTypes {
    public static final List<DeviceType> SUPPORTED = List.of(
            DeviceType.MIBAND8, DeviceType.MIBAND9, DeviceType.MIBAND10, DeviceType.MIBAND11);

    private OpenBandDeviceTypes() {}

    public static boolean supports(DeviceType type) {
        return SUPPORTED.contains(type);
    }
}
