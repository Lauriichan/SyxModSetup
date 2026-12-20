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

public enum SteamErrorResult {
    
    OK(1),
    FAIL(2),
    NO_CONNECTION(3),
    INVALID_PASSWORD(5),
    LOGGED_IN_ELSEWHERE(6),
    INVALID_PROTOCOL_VERSION(7),
    INVALID_PARAMETER(8),
    FILE_NOT_FOUND(9),
    BUSY(10),
    INVALID_STATE(11),
    INVALID_NAME(12),
    INVALID_EMAIL(13),
    DUPLICATED_NAME(14),
    ACCESS_DENIED(15),
    TIMEOUT(16),
    BANNED(17),
    ACCOUNT_NOT_FOUND(18),
    INVALID_STEAM_ID(19),
    SERVICE_UNAVAILABLE(20),
    NOT_LOGGED_ON(21),
    PENDING(22),
    ENCRYPTION_FAILURE(23),
    INSUFFICIENT_PRIVILEGES(24),
    LIMIT_EXCEEDED(25),
    REVOKED(26),
    EXPIRED(27),
    ALREADY_REDEEMED(28),
    DUPLICATED_REQUEST(29),
    ALREADY_OWNED(30),
    IP_NOT_FOUND(31),
    FAILED_WRITE_DATA_STORE(32), // Original: PersistFailed
    FAILED_ACQUIRE_ACCESS_LOCK(33), // Original: LockingFailed
    LOGON_SESSION_REPLACED(34),
    CONNECT_FAILED(35),
    HANDSHAKE_FAILED(36),
    IO_FAILURE(37),
    REMOTE_DISCONNECTED(38),
    SHOPPING_CART_NOT_FOUND(39),
    BLOCKED(40),
    IGNORED(41),
    NO_MATCH(42),
    ACCOUNT_DISABLED(43),
    SERVICE_READ_ONLY(44),
    ACCOUNT_NOT_FEATURED(45),
    ADMINISTRATOR_OK(46),
    CONTENT_VERSION_MISMATCH(47), // Original: ContentVersion
    TRY_ANOTHER_CM(48),
    PASSWORD_REQUIRED_TO_KICK_SESSION(49),
    ALREADY_LOGGED_IN_ELSEWHERE(50),
    SUSPENDED(51),
    CANCELLED(52),
    DATA_CORRUPTION(53),
    DISK_FULL(54),
    REMOTE_CALL_FAILED(55),
    PASSWORD_UNSET(56),
    EXTERNAL_ACCOUNT_UNLINKED(57),
    PSN_TICKET_INVALID(58),
    EXTERNAL_ACCOUNT_ALREADY_LINKED(59),
    REMOTE_FILE_CONFLICT(60),
    ILLEGAL_PASSWORD(61),
    SAME_AS_PREVIOUS_VALUE(62),
    ACCOUNT_LOGON_DENIED(63),
    CANNOT_USE_OLD_PASSWORD(64),
    INVALID_LOGIN_AUTH_CODE(65),
    ACCOUNT_LOGON_DENIED_NO_MAIL(66),
    HARDWARE_NOT_CAPABLE_OF_IPT(67),
    IPT_INIT_ERROR(68),
    PARENTAL_CONTROL_RESTRICTED(69),
    FACEBOOK_QUERY_ERROR(70),
    EXPIRED_LOGIN_AUTH_CODE(71),
    IP_LOGIN_RESTRICTION_FAILED(72),
    ACCOUNT_LOCKED_DOWN(73),
    ACCOUNT_LOGON_DENIED_VERIFIED_EMAIL_REQURIED(74),
    NO_MATCHING_URL(75),
    BAD_RESPONSE(76),
    REQUIRE_PASSWORD_REENTRY(77),
    VALUE_OUT_OF_RANGE(78),
    UNEXPECTED_ERROR(79),
    DISABLED(80),
    INVALID_CEG_SUBMISSION(81),
    RESTRICTED_DEVICE(82),
    REGION_LOCKED(83),
    RATE_LIMIT_EXCEEDED(84),
    ACCOUNT_LOGIN_DENIED_NEED_TWO_FACTOR(85),
    ITEM_DELETED(86),
    ACCOUNT_LOGIN_DENIED_THROTTLE(87),
    TWO_FACTOR_CODE_MISMATCH(88),
    TWO_FACTOR_ACTIVATION_CODE_MISMATCH(89),
    ACCOUNT_ASSOCIATED_TO_MULTIPLE_PARTNERS(90),
    NOT_MODIFIED(91),
    NO_MOBILE_DEVICE(92),
    TIME_NOT_SYNCED(93),
    SMS_CODE_FAILED(94),
    ACCOUNT_LIMIT_EXCEEDED(95),
    ACCOUNT_ACTIVITY_LIMIT_EXCEEDED(96),
    PHONE_ACTIVITY_LIMIT_EXCEEDED(97),
    REFUND_TO_WALLET(98),
    EMAIL_SEND_FAILURE(99),
    NOT_SETTLED(100),
    NEED_CAPTCHA(101),
    GSLT_DENIED(102),
    GS_OWNER_DENIED(103),
    INVALID_ITEM_TYPE(104),
    IP_BANNED(105),
    GSLT_EXPIRED(106),
    INSUFFICIENT_FUNDS(107),
    TOO_MANY_PENDING(108),
    NO_SITE_LICENSES_FOUND(109),
    WG_NETWORK_SEND_EXCEEDED(110),
    ACCOUNT_NOT_FRIENDS(111),
    LIMITED_USER_ACCOUNT(112),
    CANT_REMOVE_ITEM(113),
    ACCOUNT_DELETED(114),
    EXISTING_USER_CANCELLED_LICENSE(115),
    COMMUNITY_COOLDOWN(116),
    NO_LAUNCHER_SPECIFIED(117),
    MUST_AGREE_TO_SSA(118),
    LAUNCHER_MIGRATED(119),
    STEAM_REALM_MISMATCH(120),
    INVALID_SIGNATURE(121),
    PARSE_FAILURE(122),
    NO_VERIFIED_PHONE(123),
    INSUFFICIENT_BATTERY(124),
    CHARGER_REQUIRED(125),
    CACHED_CREDENTIAL_INVALID(126),
    PHONE_NUMBER_IS_VOIP(127),
    NOT_SUPPORTED(128),
    FAMILY_SIZE_LIMIT_EXCEEDED(129);
    
    private static final SteamErrorResult[] values = values();
    // Start with highest values
    private static final int[] gaps = new int[] {
        4
    };
    
    public static SteamErrorResult byCode(int code) {
        if (code < 1 || code > values.length + gaps.length) {
            return null;
        }
        for (int gap : gaps) {
            if (gap == code) {
                return null;
            }
            if (code > gap) {
                code--;
            }
        }
        return values[code - 1];
    }
    
    private final int code;
    private final String codeName = Helper.formatName(name());
    
    SteamErrorResult(int code) {
        this.code = code;
    }
    
    public final int code() {
        return code;
    }
    
    public final String codeName() {
        return codeName;
    }
    
    @Override
    public String toString() {
        return "%s %s".formatted(code, codeName);
    }
    
}
