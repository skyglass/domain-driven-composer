# CloudBeaver Community Edition with ddc-jdbc (ADR-199): the plugin declares and enables the driver, and the driver's
# self-contained jar lies in the server's drivers folder. Build it from a folder that holds this Dockerfile, the plugin
# jar as ddc-cloudbeaver.jar, and the self-contained jar of ddc-jdbc as ddc-jdbc.jar:
#   docker build -t ddc-cloudbeaver <folder>
FROM dbeaver/cloudbeaver:26.3.0
COPY ddc-cloudbeaver.jar /opt/cloudbeaver/server/plugins/io.github.skyglass.ddc.cloudbeaver.jar
COPY ddc-jdbc.jar /opt/cloudbeaver/drivers/ddc-jdbc/ddc-jdbc.jar
RUN sed -i 's|^osgi.bundles=|osgi.bundles=reference\\:file\\:io.github.skyglass.ddc.cloudbeaver.jar@4,|' \
        /opt/cloudbeaver/server/configuration/config.ini \
    && grep -q 'io.github.skyglass.ddc.cloudbeaver.jar@4' /opt/cloudbeaver/server/configuration/config.ini
