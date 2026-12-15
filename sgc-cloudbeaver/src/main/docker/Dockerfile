# CloudBeaver Community Edition with sgc-jdbc (ADR-199): the plugin declares and enables the driver, and the driver's
# self-contained jar lies in the server's drivers folder. Build it from a folder that holds this Dockerfile, the plugin
# jar as sgc-cloudbeaver.jar, and the self-contained jar of sgc-jdbc as sgc-jdbc.jar:
#   docker build -t sgc-cloudbeaver <folder>
FROM dbeaver/cloudbeaver:26.3.0
COPY sgc-cloudbeaver.jar /opt/cloudbeaver/server/plugins/net.skycomposer.sgc.cloudbeaver.jar
COPY sgc-jdbc.jar /opt/cloudbeaver/drivers/sgc-jdbc/sgc-jdbc.jar
RUN sed -i 's|^osgi.bundles=|osgi.bundles=reference\\:file\\:net.skycomposer.sgc.cloudbeaver.jar@4,|' \
        /opt/cloudbeaver/server/configuration/config.ini \
    && grep -q 'net.skycomposer.sgc.cloudbeaver.jar@4' /opt/cloudbeaver/server/configuration/config.ini
