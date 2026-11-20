# AWSR demo Traefik runbook

The AWSR overlay reuses the OPS2 Gateway and does not enable routes. Before
installing Traefik, verify that the K3s bundled Traefik is disabled or remove
this chart from the installation plan; two controllers are not supported.

The migration values use an internal `ClusterIP`, disable ACME/Let's Encrypt,
and require an owner-provisioned TLS Secret for any future `IngressRoute`.
There is no public DNS, NodePort, LoadBalancer, Funnel, or certificate request
in this source package.

The Gateway remains at `replicas: 0` with empty routes and a placeholder image.
Those interlocks are released only after the R03 integration gaps are resolved.
