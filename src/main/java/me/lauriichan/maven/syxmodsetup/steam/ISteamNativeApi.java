/*
 * Copyright 2026 Lauriichan
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package me.lauriichan.maven.syxmodsetup.steam;

import com.sun.jna.Library;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.ByteByReference;
import com.sun.jna.ptr.LongByReference;

interface ISteamNativeApi extends Library {
    
    abstract class SteamStructure extends Structure {
        
        private final int id;
        
        public SteamStructure(int id) {
            this.id = id;
        }
        
        public final int id() {
            return id;
        }
        
        @Override
        protected int getNativeAlignment(Class<?> type, Object value, boolean isFirstElement) {
            int alignment = super.getNativeAlignment(type, value, isFirstElement);
            return Platform.isWindows() ? alignment : Math.min(alignment, 4);
        }
        
    }

    @Structure.FieldOrder({"result", "fileId", "userNeedsToAcceptWorkshopLegalAgreement"})
    class CreateItemResult extends SteamStructure {
        
        public CreateItemResult() {
            super(3403);
        }
        
        public int result;
        
        public long fileId;
        
        public byte userNeedsToAcceptWorkshopLegalAgreement;
        
    }
    
    @Structure.FieldOrder({"result", "userNeedsToAcceptWorkshopLegalAgreement", "fileId"})
    class SubmitItemUpdateResult extends SteamStructure {
        
        public SubmitItemUpdateResult() {
            super(3404);
        }
        
        public int result;
        
        public long fileId;
        
        public byte userNeedsToAcceptWorkshopLegalAgreement;
        
    }
    
    /**
     * @param errorMessage max bytes 1024
     * 
     * @return initResult
     */
    int SteamAPI_InitFlat(byte[] errorMessage);
    
    void SteamAPI_Shutdown();
    void SteamAPI_RunCallbacks();
    
    Pointer SteamAPI_SteamApps_v008();
    Pointer SteamAPI_SteamUGC_v021();
    Pointer SteamAPI_SteamUtils_v010();
    
    /**
     * @param steamApps
     * @param appId
     * @param folderPath (UTF-8)
     * @param folderPathByteSize
     * 
     * @return
     */
    int SteamAPI_ISteamApps_GetAppInstallDir(Pointer steamApps, int appId, byte[] folderPath, int folderPathByteSize);
    
    /**
     * @param steamUGC
     * @param appId
     * @param fileType
     * 
     * @return steamCallHandle
     */
    long SteamAPI_ISteamUGC_CreateItem(Pointer steamUGC, int appId, int fileType);
    
    /**
     * @param steamUGC
     * @param appId
     * @param fileId
     * 
     * @return itemUpdateHandle
     */
    long SteamAPI_ISteamUGC_StartItemUpdate(Pointer steamUGC, int appId, long fileId);
    
    /**
     * @param steamUGC
     * @param itemUpdateHandle
     * @param title max 128 zeichen
     * 
     * @return {@code true} = set, {@code false} = not set
     */
    boolean SteamAPI_ISteamUGC_SetItemTitle(Pointer steamUGC, long itemUpdateHandle, String title);
    
    /**
     * @param steamUGC
     * @param itemUpdateHandle
     * @param contentFolderPath absolute file path (max chars => win: 260, linux: 4096, mac: 1024)
     * 
     * @return {@code true} = set, {@code false} = folder doesn't exist or update handle is invalid
     */
    boolean SteamAPI_ISteamUGC_SetItemContent(Pointer steamUGC, long itemUpdateHandle, String contentFolderPath);
    
    /**
     * @param steamUGC
     * @param itemUpdateHandle
     * @param changeNote nullable
     * 
     * @return steamCallHandle
     */
    long SteamAPI_ISteamUGC_SubmitItemUpdate(Pointer steamUGC, long itemUpdateHandle, String changeNote);
    
    /**
     * @param steamUGC
     * @param itemUpdateHandle
     * @param bytesProcessed
     * @param bytesTotal
     * 
     * @return updateStatus
     */
    int SteamAPI_ISteamUGC_GetItemUpdateProgress(Pointer steamUGC, long itemUpdateHandle, LongByReference bytesProcessed, LongByReference bytesTotal);
    
    /**
     * @param steamUtils
     * @param steamCallHandle
     * @param statusCode
     * 
     * @return {@code true} = done, {@code false} = working
     */
    boolean SteamAPI_ISteamUtils_IsAPICallCompleted(Pointer steamUtils, long steamCallHandle, ByteByReference statusCode);
    
    /**
     * @param steamUtils
     * @param steamCallHandle
     * @param resultCallback
     * @param resultCallbackByteSize
     * @param resultCallbackId
     * @param failed
     * 
     * @return {@code true} = success, {@code false} = failed
     */
    boolean SteamAPI_ISteamUtils_GetAPICallResult(Pointer steamUtils, long steamCallHandle, Structure resultCallback, int resultCallbackByteSize, int resultCallbackId, ByteByReference failed);
    
    /**
     * @param steamUtils
     * @param steamCallHandle
     * 
     * @return callFailureReason
     */
    int SteamAPI_ISteamUtils_GetAPICallFailureReason(Pointer steamUtils, long steamCallHandle);
    
}
