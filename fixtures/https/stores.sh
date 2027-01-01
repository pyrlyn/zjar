#!/bin/sh
# stores.sh DIR: writes the certificates of the server to DIR, trust.jks and trust.p12 with the one that signs them,
# and client.p12 with keys for clients.
set -eu
mkdir -p "$1"
cd "$1"
tool() { keytool "$@" -storetype JKS -storepass password -keypass password 2>>keytool.txt; }
tool -genkeypair -keyalg RSA -keysize 2048 -keystore authority.jks -alias it -dname CN=authority -validity 400 -ext BasicConstraints:critical=ca:true
tool -exportcert -keystore authority.jks -alias it -file authority.der
tool -importcert -noprompt -keystore trust.jks -alias authority -file authority.der
keytool -importcert -noprompt -storetype PKCS12 -storepass password -keystore trust.p12 -alias authority -file authority.der 2>>keytool.txt

# NAME START OPTION…: one that the authority signs, for 30 days
signed() {
    name=$1 start=$2
    shift 2
    tool -genkeypair -keyalg RSA -keysize 2048 -keystore "$name.jks" -alias it -dname "CN=$name"
    tool -certreq -keystore "$name.jks" -alias it -file "$name.csr"
    tool -gencert -keystore authority.jks -alias it -infile "$name.csr" -outfile "$name.der" -startdate "$start" -validity 30 -ext EKU=serverAuth "$@"
    tool -importcert -noprompt -keystore "$name.jks" -alias authority -file authority.der
    tool -importcert -noprompt -keystore "$name.jks" -alias it -file "$name.der"
}
here=SAN=dns:localhost,ip:127.0.0.1
signed good -1d -ext "$here" &
signed other -1d -ext SAN=dns:other.example &
signed names -1d &
signed old -90d -ext "$here" &
# client.p12 has two of the authority and one of nobody.
own() { keytool "$@" -storetype PKCS12 -storepass password -keystore client.p12 2>>keytool.txt; }
{
    own -genkeypair -keyalg RSA -keysize 2048 -alias stranger -dname CN=stranger -validity 30
    own -genkeypair -keyalg EC -groupname secp256r1 -alias ec -dname CN=ec
    own -genkeypair -keyalg RSA -keysize 2048 -alias rsa -dname CN=rsa
    own -importcert -noprompt -alias authority -file authority.der
    for one in ec rsa; do
        own -certreq -alias $one -file $one.csr
        tool -gencert -keystore authority.jks -alias it -infile $one.csr -outfile $one.der -startdate -1d -validity 30 -ext EKU=clientAuth
        own -importcert -noprompt -alias $one -file $one.der
    done
} &
# Nobody knows who signs this one, and the next one is signed by one that may not sign.
tool -genkeypair -keyalg RSA -keysize 2048 -keystore unknown.jks -alias it -dname CN=unknown -validity 30 -ext EKU=serverAuth -ext "$here" &
wait
tool -genkeypair -keyalg RSA -keysize 2048 -keystore forged.jks -alias it -dname CN=forged
tool -certreq -keystore forged.jks -alias it -file forged.csr
tool -gencert -keystore good.jks -alias it -infile forged.csr -outfile forged.der -validity 30 -ext EKU=serverAuth -ext "$here"
for one in authority good; do tool -importcert -noprompt -keystore forged.jks -alias $one -file $one.der; done
tool -importcert -noprompt -keystore forged.jks -alias it -file forged.der
