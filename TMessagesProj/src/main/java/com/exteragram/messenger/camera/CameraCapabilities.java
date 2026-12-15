package com.exteragram.messenger.camera;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaRecorder;
import android.os.Build;
import android.util.Range;
import android.util.Size;

import org.telegram.messenger.FileLog;

/**
 * Reads what the device cameras report through Camera2 characteristics.
 * Used by the camera diagnostics screen and the auto-tune action; it never opens a camera.
 */
public final class CameraCapabilities {

    private static final int CAPABILITY_DYNAMIC_RANGE_TEN_BIT = 18;

    public boolean camera2Available;
    public boolean can4K;
    public boolean can60Fps;
    public boolean wideAngle;
    public boolean opticalStabilization;
    public boolean videoStabilization;
    public boolean hdr;
    public int cameraCount;

    private CameraCapabilities() {
    }

    public static CameraCapabilities read(Context context) {
        final CameraCapabilities report = new CameraCapabilities();
        try {
            final CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            if (manager == null) {
                return report;
            }
            final String[] ids = manager.getCameraIdList();
            report.camera2Available = ids.length > 0;
            report.cameraCount = ids.length;
            for (String id : ids) {
                try {
                    report.collect(manager.getCameraCharacteristics(id));
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return report;
    }

    private void collect(CameraCharacteristics chars) {
        final StreamConfigurationMap map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map != null) {
            final Size[] sizes = map.getOutputSizes(MediaRecorder.class);
            if (sizes != null) {
                for (Size size : sizes) {
                    if (Math.max(size.getWidth(), size.getHeight()) >= 3840) {
                        can4K = true;
                        break;
                    }
                }
            }
        }
        final Range<Integer>[] fps = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (fps != null) {
            for (Range<Integer> range : fps) {
                if (range.getUpper() >= 60) {
                    can60Fps = true;
                    break;
                }
            }
        }
        final float[] focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        final Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
        if (focal != null && focal.length > 0 && focal[0] < 3.0f
                && facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
            wideAngle = true;
        }
        final int[] ois = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        if (ois != null) {
            for (int mode : ois) {
                if (mode == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) {
                    opticalStabilization = true;
                }
            }
        }
        final int[] eis = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES);
        if (eis != null) {
            for (int mode : eis) {
                if (mode == CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON) {
                    videoStabilization = true;
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            final int[] caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            if (caps != null) {
                for (int cap : caps) {
                    if (cap == CAPABILITY_DYNAMIC_RANGE_TEN_BIT) {
                        hdr = true;
                    }
                }
            }
        }
    }
}
