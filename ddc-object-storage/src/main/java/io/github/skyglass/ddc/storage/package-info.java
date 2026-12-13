/**
 * One port to keep objects in S3-compatible object storage (ADR-155): {@link io.github.skyglass.ddc.storage.ObjectStorage},
 * with a directory for tests and single-instance use, and S3 for SeaweedFS and Amazon S3. No type of a storage SDK
 * leaves this package.
 */
package io.github.skyglass.ddc.storage;
