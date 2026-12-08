package com.aayushmiglani.c2pa.internal;

import com.aayushmiglani.c2pa.C2paOptions;
import com.aayushmiglani.c2pa.TrustList;
import java.util.Locale;
import java.util.stream.Collectors;

final class SettingsJson {

    private SettingsJson() {
    }

    static String from(C2paOptions options) {
        TrustList trust = options.trustList();
        String anchors = trust.anchors().stream().map(SettingsJson::anchor).collect(Collectors.joining(","));
        String core = options.allowedNetworkHosts()
                .map(hosts -> "\"core\":{\"allowed_network_hosts\":["
                        + hosts.stream().map(Json::quote).collect(Collectors.joining(",")) + "]},")
                .orElse("");
        return "{\"version\":1,"
                + core
                + "\"verify\":{"
                + "\"verify_after_reading\":true,"
                + "\"verify_trust\":" + trust.verifyTrust() + ","
                + "\"verify_timestamp_trust\":" + trust.verifyTrust() + ","
                + "\"remote_manifest_fetch\":" + options.remoteManifestFetch() + ","
                + "\"ocsp_fetch\":" + options.ocspFetch()
                + "},"
                + "\"trust\":{\"anchors\":[" + anchors + "]}"
                + "}";
    }

    private static String anchor(TrustList.Anchors anchors) {
        StringBuilder out = new StringBuilder("{")
                .append("\"trust_kind\":").append(Json.quote(anchors.kind().name().toLowerCase(Locale.ROOT)))
                .append(",\"trust_anchors\":").append(Json.quote(anchors.pem()));
        anchors.extendedKeyUsages().ifPresent(value -> out.append(",\"trust_config\":").append(Json.quote(value)));
        anchors.allowedCertificates().ifPresent(value -> out.append(",\"allowed_list\":").append(Json.quote(value)));
        return out.append('}').toString();
    }
}
