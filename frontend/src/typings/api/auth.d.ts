declare namespace Api {
  /**
   * namespace Auth
   *
   * backend api module: "auth"
   */
  namespace Auth {
    interface LoginToken {
      token: string;
      refreshToken: string;
      mfaRequired?: boolean;
      mfaToken?: string;
      mfaSetupRequired?: boolean;
    }

    interface MfaStatus {
      enabled: boolean;
      recoveryCodesRemaining: number;
      confirmedAt: string | null;
    }

    interface MfaSetup {
      secret: string;
      otpauthUri: string;
      qrCode: string;
      issuer: string;
    }

    interface UserInfo {
      userId: string;
      userName: string;
      roles: string[];
      buttons: string[];
      mustChangePassword: boolean;
      tenantId: string;
      tenantCode: string | null;
    }
  }
}
