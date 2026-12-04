/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.util.Range;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;

import java.util.ArrayList;
import java.util.List;

public class ImageAdjustManager {
    private static final String TAG = "ImageAdjustManager";
    
    private final Context context;
    private final AppConfig appConfig;
    private final List<SingleCamera> cameras = new ArrayList<>();
    
    private int exposureCompensation = 0;
    private int awbMode = AppConfig.AWB_MODE_DEFAULT;
    private int tonemapMode = AppConfig.TONEMAP_MODE_DEFAULT;
    private int edgeMode = AppConfig.EDGE_MODE_DEFAULT;
    private int noiseReductionMode = AppConfig.NOISE_REDUCTION_DEFAULT;
    private int effectMode = AppConfig.EFFECT_MODE_DEFAULT;
    
    private Range<Integer> exposureRange = null;
    private int[] supportedAwbModes = null;
    private int[] supportedTonemapModes = null;
    private int[] supportedEdgeModes = null;
    private int[] supportedNoiseReductionModes = null;
    private int[] supportedEffectModes = null;
    
    public ImageAdjustManager(Context context) {
        this.context = context;
        this.appConfig = new AppConfig(context);
        
        loadParamsFromConfig();
    }
    
    private void loadParamsFromConfig() {
        exposureCompensation = appConfig.getExposureCompensation();
        awbMode = appConfig.getAwbMode();
        tonemapMode = appConfig.getTonemapMode();
        edgeMode = appConfig.getEdgeMode();
        noiseReductionMode = appConfig.getNoiseReductionMode();
        effectMode = appConfig.getEffectMode();
        
        AppLog.d(TAG, "Loaded params from config: exposure=" + exposureCompensation + 
                ", awb=" + awbMode + ", tonemap=" + tonemapMode);
    }
    
    public void saveParamsToConfig() {
        appConfig.setExposureCompensation(exposureCompensation);
        appConfig.setAwbMode(awbMode);
        appConfig.setTonemapMode(tonemapMode);
        appConfig.setEdgeMode(edgeMode);
        appConfig.setNoiseReductionMode(noiseReductionMode);
        appConfig.setEffectMode(effectMode);
        
        AppLog.d(TAG, "Saved params to config");
    }
    
    public void registerCamera(SingleCamera camera) {
        if (camera != null && !cameras.contains(camera)) {
            cameras.add(camera);
            
            if (appConfig.isImageAdjustEnabled()) {
                camera.setImageAdjustEnabled(true);
            }
            
            if (cameras.size() == 1) {
                detectSupportedParams(camera);
            }
            
            AppLog.d(TAG, "Registered camera: " + camera.getCameraId() + ", total: " + cameras.size());
        }
    }
    
    public void clearCameras() {
        cameras.clear();
        AppLog.d(TAG, "Cleared all cameras");
    }
    
    private void detectSupportedParams(SingleCamera camera) {
        exposureRange = camera.getExposureCompensationRange();
        supportedAwbModes = camera.getSupportedAwbModes();
        supportedTonemapModes = camera.getSupportedTonemapModes();
        supportedEdgeModes = camera.getSupportedEdgeModes();
        supportedNoiseReductionModes = camera.getSupportedNoiseReductionModes();
        supportedEffectModes = camera.getSupportedEffectModes();
        
        AppLog.d(TAG, "Detected supported params:");
        AppLog.d(TAG, "  Exposure range: " + (exposureRange != null ? exposureRange.toString() : "null"));
        AppLog.d(TAG, "  AWB modes: " + (supportedAwbModes != null ? supportedAwbModes.length : 0));
        AppLog.d(TAG, "  Tonemap modes: " + (supportedTonemapModes != null ? supportedTonemapModes.length : 0));
        AppLog.d(TAG, "  Edge modes: " + (supportedEdgeModes != null ? supportedEdgeModes.length : 0));
        AppLog.d(TAG, "  Noise reduction modes: " + (supportedNoiseReductionModes != null ? supportedNoiseReductionModes.length : 0));
        AppLog.d(TAG, "  Effect modes: " + (supportedEffectModes != null ? supportedEffectModes.length : 0));
    }
    
    public int updateAllCameras() {
        if (!appConfig.isImageAdjustEnabled()) {
            AppLog.d(TAG, "Image adjust not enabled, skip update");
            return 0;
        }
        
        int successCount = 0;
        for (SingleCamera camera : cameras) {
            boolean success = camera.updateImageAdjustParams(
                exposureCompensation,
                awbMode,
                tonemapMode,
                edgeMode,
                noiseReductionMode,
                effectMode
            );
            if (success) {
                successCount++;
            }
        }
        
        AppLog.d(TAG, "Updated " + successCount + "/" + cameras.size() + " cameras");
        
        return successCount;
    }
    
    public void resetToDefault() {
        exposureCompensation = 0;
        awbMode = AppConfig.AWB_MODE_DEFAULT;
        tonemapMode = AppConfig.TONEMAP_MODE_DEFAULT;
        edgeMode = AppConfig.EDGE_MODE_DEFAULT;
        noiseReductionMode = AppConfig.NOISE_REDUCTION_DEFAULT;
        effectMode = AppConfig.EFFECT_MODE_DEFAULT;
        
        appConfig.resetImageAdjustParams();
        
        updateAllCameras();
        
        AppLog.d(TAG, "Reset all params to default");
    }
    
    public int getExposureCompensation() {
        return exposureCompensation;
    }
    
    public void setExposureCompensation(int value) {
        if (exposureRange != null) {
            this.exposureCompensation = Math.max(exposureRange.getLower(), 
                    Math.min(value, exposureRange.getUpper()));
        } else {
            this.exposureCompensation = value;
        }
    }
    
    public int getAwbMode() {
        return awbMode;
    }
    
    public void setAwbMode(int mode) {
        this.awbMode = mode;
    }
    
    public int getTonemapMode() {
        return tonemapMode;
    }
    
    public void setTonemapMode(int mode) {
        this.tonemapMode = mode;
    }
    
    public int getEdgeMode() {
        return edgeMode;
    }
    
    public void setEdgeMode(int mode) {
        this.edgeMode = mode;
    }
    
    public int getNoiseReductionMode() {
        return noiseReductionMode;
    }
    
    public void setNoiseReductionMode(int mode) {
        this.noiseReductionMode = mode;
    }
    
    public int getEffectMode() {
        return effectMode;
    }
    
    public void setEffectMode(int mode) {
        this.effectMode = mode;
    }
    
    public Range<Integer> getExposureRange() {
        return exposureRange;
    }
    
    public int[] getSupportedAwbModes() {
        return supportedAwbModes;
    }
    
    public int[] getSupportedTonemapModes() {
        return supportedTonemapModes;
    }
    
    public int[] getSupportedEdgeModes() {
        return supportedEdgeModes;
    }
    
    public int[] getSupportedNoiseReductionModes() {
        return supportedNoiseReductionModes;
    }
    
    public int[] getSupportedEffectModes() {
        return supportedEffectModes;
    }
    
    public boolean isExposureCompensationSupported() {
        return exposureRange != null && !exposureRange.getLower().equals(exposureRange.getUpper());
    }
    
    public boolean isAwbModeSupported() {
        return supportedAwbModes != null && supportedAwbModes.length > 1;
    }
    
    public boolean isTonemapModeSupported() {
        return supportedTonemapModes != null && supportedTonemapModes.length > 1;
    }
    
    public boolean isEdgeModeSupported() {
        return supportedEdgeModes != null && supportedEdgeModes.length > 1;
    }
    
    public boolean isNoiseReductionModeSupported() {
        return supportedNoiseReductionModes != null && supportedNoiseReductionModes.length > 1;
    }
    
    public boolean isEffectModeSupported() {
        return supportedEffectModes != null && supportedEffectModes.length > 1;
    }
}
