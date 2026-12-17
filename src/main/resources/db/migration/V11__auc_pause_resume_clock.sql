/* HueBid V2 additive update: paused auction clock. Never alter Flyway V1-V10. */
IF OBJECT_ID(N'dbo.PHIENDAUGIA', N'U') IS NULL
    THROW 52111, 'AUC table PHIENDAUGIA is missing; apply V7 first', 1;
IF COL_LENGTH('dbo.PHIENDAUGIA', 'TamDungLuc') IS NULL
    ALTER TABLE dbo.PHIENDAUGIA ADD TamDungLuc DATETIME2(3) NULL;
